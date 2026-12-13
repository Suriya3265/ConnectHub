import { DatePipe, DecimalPipe } from '@angular/common';
import { Component, CUSTOM_ELEMENTS_SCHEMA, DestroyRef, HostListener, OnDestroy, OnInit, computed, inject, signal } from '@angular/core';
import { takeUntilDestroyed } from '@angular/core/rxjs-interop';
import { Router, RouterLink } from '@angular/router';
import { Subject, catchError, debounceTime, distinctUntilChanged, finalize, of, switchMap } from 'rxjs';
import { firstValueFrom } from 'rxjs';
import { AuthService } from '../../core/auth.service';
import { ChatApiService } from '../../core/chat-api.service';
import { ChatAttachment, ChatEvent, ChatMessage, ConversationSummary, MessageReceiptUpdate, ReactionUpdate, UserSummary } from '../../core/chat.models';
import { StompChatService } from '../../core/stomp-chat.service';
import 'emoji-picker-element';

@Component({
  standalone: true,
  imports: [DatePipe, DecimalPipe, RouterLink],
  schemas: [CUSTOM_ELEMENTS_SCHEMA],
  templateUrl: './home.component.html',
  styleUrl: './home.component.css',
})
export class HomeComponent implements OnInit, OnDestroy {
  readonly auth = inject(AuthService);
  readonly realtime = inject(StompChatService);
  private readonly api = inject(ChatApiService);
  private readonly router = inject(Router);
  private readonly destroyRef = inject(DestroyRef);

  readonly conversations = signal<ConversationSummary[]>([]);
  readonly selectedId = signal<number | null>(null);
  readonly selectedConversation = computed(
    () => this.conversations().find((conversation) => conversation.id === this.selectedId()) ?? null,
  );
  readonly availableForwardTargets = computed(() =>
    this.conversations().filter((conversation) => conversation.id !== this.selectedId()));
  readonly messages = signal<ChatMessage[]>([]);
  readonly searchQuery = signal('');
  readonly searchResults = signal<UserSummary[]>([]);
  readonly searchError = signal('');
  readonly pageError = signal('');
  readonly draft = signal('');
  readonly loadingConversations = signal(true);
  readonly loadingMessages = signal(false);
  readonly loadingOlder = signal(false);
  readonly hasMoreMessages = signal(false);
  readonly olderPage = signal(1);
  readonly searchBusy = signal(false);
  readonly emojiPickerOpen = signal(false);
  readonly mentionPickerOpen = signal(false);
  readonly replyTarget = signal<ChatMessage | null>(null);
  readonly mentionedUserIds = signal<number[]>([]);
  readonly pendingAttachments = signal<ChatAttachment[]>([]);
  readonly uploadingAttachments = signal(0);
  readonly notificationPermission = signal(this.currentNotificationPermission());
  readonly pushNotificationsEnabled = signal(false);
  readonly actionNotice = signal('');
  readonly forwardingMessageId = signal<number | null>(null);
  readonly reactionPickerMessageId = signal<number | null>(null);
  readonly groupComposerOpen = signal(false);
  readonly groupName = signal('');
  readonly groupMembers = signal<UserSummary[]>([]);
  readonly profileUser = signal<UserSummary | null>(null);
  readonly profileEditing = signal(false);
  readonly profileDisplayName = signal('');
  readonly profileBio = signal('');
  readonly savingProfile = signal(false);
  readonly translatedMessages = signal<ReadonlyMap<number, string>>(new Map());
  readonly translatingMessageId = signal<number | null>(null);
  readonly translationLanguage = signal(this.readTranslationLanguage());
  readonly translationLanguages = [{ code: 'es', name: 'Spanish' }, { code: 'fr', name: 'French' }, { code: 'de', name: 'German' }, { code: 'hi', name: 'Hindi' }, { code: 'ta', name: 'Tamil' }, { code: 'ja', name: 'Japanese' }, { code: 'zh-CN', name: 'Chinese' }];
  readonly reactionOptions = ['👍', '❤️', '😂', '😮', '😢', '🔥'];

  private readonly searchTerms = new Subject<string>();
  private readonly conversationUnsubscribers = new Map<number, () => void>();
  private notificationRegistration: ServiceWorkerRegistration | null = null;
  private readonly pageNotifications = new Map<number, Set<Notification>>();
  private readonly serviceWorkerMessageHandler = (event: MessageEvent<{ type?: string; conversationId?: number }>) => {
    if (event.data?.type !== 'OPEN_CONNECTHUB_CHAT' || !event.data.conversationId) return;
    const conversation = this.conversations().find((item) => item.id === event.data?.conversationId);
    if (conversation) this.selectConversation(conversation);
  };

  constructor() {
    this.searchTerms.pipe(
      debounceTime(250),
      distinctUntilChanged(),
      switchMap((query) => {
        this.searchBusy.set(query.length >= 2);
        this.searchError.set('');
        if (query.length < 2) return of([] as UserSummary[]);
        return this.api.searchUsers(query).pipe(
          catchError(() => {
            this.searchError.set('Could not search users. Check that the backend is running.');
            return of([] as UserSummary[]);
          }),
        );
      }),
      takeUntilDestroyed(this.destroyRef),
    ).subscribe((users) => {
      this.searchBusy.set(false);
      this.searchResults.set(users);
    });
  }

  ngOnInit(): void {
    this.realtime.connect();
    void this.registerNotificationServiceWorker();
    this.loadConversations();
  }

  ngOnDestroy(): void {
    for (const unsubscribe of this.conversationUnsubscribers.values()) unsubscribe();
    this.conversationUnsubscribers.clear();
    navigator.serviceWorker?.removeEventListener('message', this.serviceWorkerMessageHandler);
  }

  @HostListener('document:click', ['$event'])
  closePickersOnOutsideClick(event: MouseEvent): void {
    if (!(event.target as HTMLElement | null)?.closest('.emoji-picker, .mention-picker, .tool-button')) {
      this.emojiPickerOpen.set(false);
      this.mentionPickerOpen.set(false);
    }
  }

  @HostListener('document:focusin', ['$event'])
  closePickersOnFocusOut(event: FocusEvent): void {
    if (!(event.target as HTMLElement | null)?.closest('.emoji-picker, .mention-picker, .tool-button')) {
      this.emojiPickerOpen.set(false);
      this.mentionPickerOpen.set(false);
    }
  }

  @HostListener('window:blur')
  closePickersWhenWindowLosesFocus(): void {
    this.emojiPickerOpen.set(false);
    this.mentionPickerOpen.set(false);
  }

  onSearchInput(event: Event): void {
    const query = (event.target as HTMLInputElement).value;
    this.searchQuery.set(query);
    this.searchError.set('');
    if (query.trim().length < 2) {
      this.searchResults.set([]);
      this.searchBusy.set(false);
      this.searchTerms.next('');
      return;
    }
    this.searchTerms.next(query.trim());
  }

  startConversation(user: UserSummary): void {
    if (this.groupComposerOpen()) { this.toggleGroupMember(user); return; }
    this.pageError.set('');
    this.api.createOrFindDirect(user.id).subscribe({
      next: (conversation) => {
        this.upsertConversation(conversation);
        this.searchQuery.set('');
        this.searchResults.set([]);
        this.selectConversation(conversation);
      },
      error: (error) => this.pageError.set(error.error?.message ?? 'Could not open this conversation.'),
    });
  }

  toggleGroupComposer(): void {
    this.groupComposerOpen.update((open) => !open);
    this.groupMembers.set([]);
    this.groupName.set('');
  }

  toggleGroupMember(user: UserSummary): void {
    this.groupMembers.update((current) => current.some((member) => member.id === user.id)
      ? current.filter((member) => member.id !== user.id) : [...current, user]);
  }

  isGroupMember(userId: number): boolean { return this.groupMembers().some((user) => user.id === userId); }

  createGroup(): void {
    const name = this.groupName().trim();
    if (!name || this.groupMembers().length < 2) return;
    this.api.createGroup(name, this.groupMembers().map((member) => member.id)).subscribe({
      next: (conversation) => {
        this.upsertConversation(conversation);
        this.groupComposerOpen.set(false);
        this.searchQuery.set('');
        this.searchResults.set([]);
        this.selectConversation(conversation);
      },
      error: (error) => this.pageError.set(error.error?.message ?? 'Could not create the group chat.'),
    });
  }

  translateMessage(message: ChatMessage): void {
    if (!message.content.trim()) return;
    this.translatingMessageId.set(message.id);
    this.api.translateMessage(message.content, this.translationLanguage()).subscribe({
      next: (translated) => {
        if (!translated) {
          this.pageError.set('Translation service could not translate this message.');
          return;
        }
        this.translatedMessages.update((current) => new Map(current).set(message.id, translated));
      },
      error: () => {
        this.translatingMessageId.set(null);
        this.pageError.set('Translation service is unavailable or its daily request limit was reached. Please try again later.');
      },
      complete: () => this.translatingMessageId.set(null),
    });
  }

  selectConversation(conversation: ConversationSummary): void {
    void this.clearConversationNotifications(conversation.id);
    if (this.selectedId() !== conversation.id) {
      this.draft.set('');
      this.discardPendingAttachments();
      this.replyTarget.set(null);
      this.mentionedUserIds.set([]);
    }
    this.selectedId.set(conversation.id);
    this.messages.set([]);
    this.pageError.set('');
    this.hasMoreMessages.set(false);
    this.olderPage.set(1);
    this.ensureSubscribed(conversation.id);
    this.loadingMessages.set(true);
    this.api.loadMessages(conversation.id, 0, 50).subscribe({
      next: (history) => {
        if (this.selectedId() !== conversation.id) return;
        this.messages.update((current) => this.mergeMessages(current, history.messages));
        this.hasMoreMessages.set(history.hasMore);
        this.olderPage.set(1);
        this.loadingMessages.set(false);
        this.scrollToLatest();
        if (!document.hidden) this.markConversationRead(conversation.id);
      },
      error: (error) => {
        if (this.selectedId() !== conversation.id) return;
        this.loadingMessages.set(false);
        this.pageError.set(error.error?.message ?? 'Could not load message history.');
      },
    });
  }

  loadOlderMessages(): void {
    const conversationId = this.selectedId();
    if (conversationId === null || this.loadingOlder() || !this.hasMoreMessages()) return;
    this.loadingOlder.set(true);
    this.api.loadMessages(conversationId, this.olderPage(), 50).subscribe({
      next: (history) => {
        if (this.selectedId() !== conversationId) return;
        this.messages.update((current) => this.mergeMessages(current, history.messages));
        this.hasMoreMessages.set(history.hasMore);
        this.olderPage.update((page) => page + 1);
        this.loadingOlder.set(false);
      },
      error: (error) => {
        this.loadingOlder.set(false);
        this.pageError.set(error.error?.message ?? 'Could not load older messages.');
      },
    });
  }

  sendMessage(): void {
    const conversationId = this.selectedId();
    const content = this.draft().trim();
    const attachments = this.pendingAttachments();
    if (conversationId === null || (!content && attachments.length === 0) || this.uploadingAttachments() > 0) return;
    if (!this.realtime.sendMessage(conversationId, {
      content,
      attachmentIds: attachments.map((attachment) => attachment.id),
      replyToMessageId: this.replyTarget()?.id ?? null,
      mentionUserIds: this.mentionedUserIds(),
      forwardedFromMessageId: null,
    })) {
      this.pageError.set('Connecting to real-time messaging. Try sending again in a moment.');
      return;
    }
    this.draft.set('');
    this.pendingAttachments.set([]);
    this.replyTarget.set(null);
    this.mentionedUserIds.set([]);
    this.emojiPickerOpen.set(false);
    this.mentionPickerOpen.set(false);
    this.pageError.set('');
  }

  addEmoji(emoji: string): void {
    this.draft.update((content) => `${content}${emoji}`);
    this.emojiPickerOpen.set(false);
    document.querySelector<HTMLTextAreaElement>('.composer textarea')?.focus();
  }

  handleEmojiClick(event: Event): void {
    const detail = (event as CustomEvent<{ unicode: string }>).detail;
    if (detail?.unicode) this.addEmoji(detail.unicode);
  }

  toggleEmojiPicker(): void {
    this.emojiPickerOpen.update((open) => !open);
    this.mentionPickerOpen.set(false);
  }

  toggleMentionPicker(): void {
    this.mentionPickerOpen.update((open) => !open);
    this.emojiPickerOpen.set(false);
  }

  insertMention(user: UserSummary): void {
    const mention = `@${user.displayName} `;
    this.draft.update((content) => `${content}${content && !content.endsWith(' ') ? ' ' : ''}${mention}`);
    this.mentionedUserIds.update((current) => current.includes(user.id) ? current : [...current, user.id]);
    this.mentionPickerOpen.set(false);
    document.querySelector<HTMLTextAreaElement>('.composer textarea')?.focus();
  }

  onDraftInput(event: Event): void {
    const content = (event.target as HTMLTextAreaElement).value;
    this.draft.set(content);
    const participant = this.selectedConversation()?.otherParticipant;
    this.mentionedUserIds.update((ids) => participant
      ? ids.filter((id) => id !== participant.id || content.includes(`@${participant.displayName}`))
      : []);
  }

  startReply(message: ChatMessage): void {
    this.replyTarget.set(message);
    document.querySelector<HTMLTextAreaElement>('.composer textarea')?.focus();
  }

  toggleForwardMenu(message: ChatMessage): void {
    this.forwardingMessageId.update((current) => current === message.id ? null : message.id);
    this.reactionPickerMessageId.set(null);
  }

  forwardMessage(message: ChatMessage, target: ConversationSummary): void {
    const sent = this.realtime.sendMessage(target.id, {
      content: '',
      attachmentIds: [],
      replyToMessageId: null,
      mentionUserIds: [],
      forwardedFromMessageId: message.id,
    });
    if (!sent) {
      this.pageError.set('Connecting to real-time messaging. Try forwarding again in a moment.');
      return;
    }
    this.actionNotice.set(`Forwarded to ${target.otherParticipant.displayName}`);
    this.forwardingMessageId.set(null);
    window.setTimeout(() => this.actionNotice.set(''), 3000);
  }

  toggleReactionPicker(messageId: number): void {
    this.reactionPickerMessageId.update((current) => current === messageId ? null : messageId);
    this.forwardingMessageId.set(null);
  }

  sendReaction(message: ChatMessage, emoji: string): void {
    if (!this.realtime.sendReaction(message.conversationId, message.id, emoji)) {
      this.pageError.set('Connecting to real-time messaging. Try reacting again in a moment.');
      return;
    }
    this.reactionPickerMessageId.set(null);
    this.pageError.set('');
  }

  onAttachmentSelection(event: Event): void {
    const input = event.target as HTMLInputElement;
    const files = Array.from(input.files ?? []);
    input.value = '';
    const remaining = 5 - this.pendingAttachments().length - this.uploadingAttachments();
    if (files.length > remaining) {
      this.pageError.set('You can attach up to five files to one message.');
    }
    const conversationId = this.selectedId();
    if (conversationId === null) return;
    for (const file of files.slice(0, Math.max(remaining, 0))) {
      if (file.size > 5 * 1024 * 1024) {
        this.pageError.set(`${file.name} is larger than 5 MB.`);
        continue;
      }
      this.uploadingAttachments.update((count) => count + 1);
      this.api.uploadAttachment(conversationId, file).pipe(
        finalize(() => this.uploadingAttachments.update((count) => Math.max(0, count - 1))),
      ).subscribe({
        next: (attachment) => {
          if (this.selectedId() !== conversationId) {
            this.api.deletePendingAttachment(attachment.id).subscribe();
            return;
          }
          this.pendingAttachments.update((current) => [...current, attachment]);
          this.pageError.set('');
        },
        error: (error) => this.pageError.set(error.error?.message ?? `Could not upload ${file.name}.`),
      });
    }
  }

  removeAttachment(attachmentId: number): void {
    this.pendingAttachments.update((current) => current.filter((item) => item.id !== attachmentId));
    this.api.deletePendingAttachment(attachmentId).subscribe();
  }

  downloadAttachment(attachment: ChatAttachment): void {
    this.api.downloadAttachment(attachment.downloadUrl).subscribe({
      next: (blob) => {
        const url = URL.createObjectURL(blob);
        const link = document.createElement('a');
        link.href = url;
        link.download = attachment.filename;
        link.click();
        window.setTimeout(() => URL.revokeObjectURL(url), 1000);
      },
      error: () => this.pageError.set(`Could not download ${attachment.filename}.`),
    });
  }

  async enableNotifications(): Promise<void> {
    if (!('Notification' in window)) {
      this.pageError.set('This browser does not support desktop notifications.');
      return;
    }
    if (Notification.permission === 'denied') {
      this.pageError.set('Notifications are blocked for this site. Allow them in your browser site settings.');
      return;
    }
    if (!('PushManager' in window) || !('serviceWorker' in navigator)) {
      this.pageError.set('Background push is not supported by this browser.');
      return;
    }
    this.notificationPermission.set(await Notification.requestPermission());
    if (this.notificationPermission() !== 'granted') return;
    try {
      const key = await firstValueFrom(this.api.getPushPublicKey());
      if (!key.enabled || !key.publicKey) {
        throw new Error('The backend has no VAPID keys configured. Set PUSH_VAPID_PUBLIC_KEY and PUSH_VAPID_PRIVATE_KEY in backend/.env, then restart the API.');
      }
      const registration = this.notificationRegistration ?? await navigator.serviceWorker.ready;
      let subscription = await registration.pushManager.getSubscription();
      if (!subscription) {
        subscription = await registration.pushManager.subscribe({
          userVisibleOnly: true,
          applicationServerKey: this.decodeVapidKey(key.publicKey),
        });
      }
      await firstValueFrom(this.api.savePushSubscription(subscription.toJSON()));
      this.notificationRegistration = registration;
      this.pushNotificationsEnabled.set(true);
      this.showSystemNotification('ConnectHub notifications enabled', 'Background push notifications are ready.');
      this.pageError.set('');
    } catch (error) {
      this.pageError.set(error instanceof Error ? error.message : 'Could not enable background push notifications.');
    }
  }

  onComposerSubmit(event: Event): void {
    event.preventDefault();
    this.sendMessage();
  }

  handleComposerKeydown(event: KeyboardEvent): void {
    if (event.key === 'Enter' && !event.shiftKey) {
      event.preventDefault();
      this.sendMessage();
    }
  }

  async signOut(): Promise<void> {
    this.discardPendingAttachments();
    const subscription = await this.notificationRegistration?.pushManager.getSubscription().catch(() => null);
    if (subscription) {
      try { await firstValueFrom(this.api.removePushSubscription(subscription.endpoint)); } catch { /* Sign out should still work offline. */ }
    }
    this.realtime.disconnect();
    this.auth.logout();
    void this.router.navigateByUrl('/login');
  }

  isOnline(user: UserSummary): boolean {
    return this.realtime.presenceByUserId().get(user.id) ?? user.online;
  }

  openOwnProfile(): void {
    const user = this.auth.user();
    if (!user) return;
    this.profileUser.set({ ...user, online: true });
    this.profileDisplayName.set(user.displayName);
    this.profileBio.set(user.bio ?? '');
    this.profileEditing.set(true);
  }

  saveProfile(): void {
    const name = this.profileDisplayName().trim();
    if (!name || this.savingProfile()) return;
    this.savingProfile.set(true);
    this.api.updateProfile(name, this.profileBio().trim()).pipe(
      finalize(() => this.savingProfile.set(false)),
    ).subscribe({
      next: (profile) => {
        this.auth.updateUserProfile({ displayName: profile.displayName, bio: profile.bio });
        this.profileUser.set(profile);
        this.profileEditing.set(false);
        this.storeTranslationLanguage(this.translationLanguage());
        this.conversations.update((current) => current.map((conversation) => ({
          ...conversation,
          participants: conversation.participants.map((person) => person.id === profile.id ? profile : person),
        })));
      },
      error: (error) => this.pageError.set(error.error?.message ?? 'Could not update your profile.'),
    });
  }

  updateTranslationLanguage(language: string): void {
    if (!this.translationLanguages.some((item) => item.code === language)) return;
    this.translationLanguage.set(language);
    this.storeTranslationLanguage(language);
  }

  initials(name: string): string {
    return name.trim().slice(0, 1).toUpperCase() || '?';
  }

  trackMessage(_index: number, message: ChatMessage): number {
    return message.id;
  }

  private loadConversations(): void {
    this.loadingConversations.set(true);
    this.api.listConversations().subscribe({
      next: (conversations) => {
        this.conversations.set(conversations);
        this.loadingConversations.set(false);
        for (const conversation of conversations) this.ensureSubscribed(conversation.id);
        if (conversations.length > 0 && this.selectedId() === null) {
          this.selectConversation(conversations[0]);
        }
      },
      error: (error) => {
        this.loadingConversations.set(false);
        this.pageError.set(error.error?.message ?? 'Could not load conversations.');
      },
    });
  }

  private ensureSubscribed(conversationId: number): void {
    if (this.conversationUnsubscribers.has(conversationId)) return;
    const unsubscribe = this.realtime.subscribeConversation(conversationId, (event) => {
      this.receiveConversationEvent(event);
    });
    this.conversationUnsubscribers.set(conversationId, unsubscribe);
  }

  private receiveMessage(message: ChatMessage): void {
    const conversationId = message.conversationId;
    this.messages.update((current) => this.selectedId() === conversationId
      ? this.mergeMessages(current, [message])
      : current);

    this.conversations.update((current) => {
      const updated = current.map((conversation) => conversation.id === conversationId
        ? { ...conversation, lastActivityAt: message.sentAt,
            unreadCount: message.sender.id !== this.auth.user()?.id
              && (this.selectedId() !== conversationId || document.hidden)
              ? conversation.unreadCount + 1 : conversation.unreadCount }
        : conversation);
      return updated.sort((first, second) =>
        Date.parse(second.lastActivityAt) - Date.parse(first.lastActivityAt));
    });
    if (this.selectedId() === conversationId) this.scrollToLatest();
    if (message.sender.id !== this.auth.user()?.id && this.selectedId() === conversationId && !document.hidden) {
      this.realtime.markRead(conversationId, message.id);
    }
    if (message.sender.id !== this.auth.user()?.id && document.hidden) {
      this.showNotification(message);
    }
  }

  private receiveConversationEvent(event: ChatEvent): void {
    if (event.eventType === 'receipt') {
      this.applyReceiptUpdate(event);
      return;
    }
    if (event.eventType === 'reaction') {
      this.applyReactionUpdate(event);
      return;
    }
    this.receiveMessage(event);
  }

  @HostListener('document:visibilitychange')
  onVisibilityChange(): void {
    const conversationId = this.selectedId();
    if (!document.hidden && conversationId !== null) {
      void this.clearConversationNotifications(conversationId);
      this.markConversationRead(conversationId);
    }
  }

  private async clearConversationNotifications(conversationId: number): Promise<void> {
    const tag = `connecthub-conversation-${conversationId}`;
    const pageNotifications = this.pageNotifications.get(conversationId);
    pageNotifications?.forEach((notification) => notification.close());
    this.pageNotifications.delete(conversationId);

    try {
      const notifications = await this.notificationRegistration?.getNotifications({ tag });
      notifications?.forEach((notification) => notification.close());
    } catch {
      // Notification dismissal is best effort; read receipts continue independently.
    }
  }

  private markConversationRead(conversationId: number): void {
    const throughMessageId = this.messages().reduce((highest, message) =>
      message.conversationId === conversationId ? Math.max(highest, message.id) : highest, 0);
    if (throughMessageId > 0) {
      this.realtime.markRead(conversationId, throughMessageId);
      this.conversations.update((items) => items.map((item) => item.id === conversationId ? { ...item, unreadCount: 0 } : item));
    }
  }

  private applyReceiptUpdate(update: MessageReceiptUpdate): void {
    if (update.readerUserId === this.auth.user()?.id) return;
    this.messages.update((current) => current.map((message) =>
      message.conversationId === update.conversationId
        && message.sender.id === this.auth.user()?.id
        && message.id <= update.throughMessageId
        && update.readAt !== null
        ? { ...message, readAt: update.readAt }
        : message));
  }

  private readTranslationLanguage(): string {
    try {
      const saved = localStorage.getItem('connecthub.translationLanguage');
      return saved && ['es', 'fr', 'de', 'hi', 'ta', 'ja', 'zh-CN'].includes(saved) ? saved : 'es';
    } catch {
      return 'es';
    }
  }

  private storeTranslationLanguage(language: string): void {
    try { localStorage.setItem('connecthub.translationLanguage', language); } catch { /* Keep the current setting for this session. */ }
  }

  private applyReactionUpdate(update: ReactionUpdate): void {
    this.messages.update((current) => current.map((message) => message.id === update.messageId
      ? {
          ...message,
          reactions: update.reactions.map((reaction) => ({
            ...reaction,
            reactedByCurrentUser: update.actorUserId === this.auth.user()?.id
              ? reaction.reactedByCurrentUser
              : message.reactions.find((previous) => previous.emoji === reaction.emoji)?.reactedByCurrentUser ?? false,
          })),
        }
      : message));
  }

  private currentNotificationPermission(): NotificationPermission | 'unsupported' {
    return typeof Notification === 'undefined' ? 'unsupported' : Notification.permission;
  }

  private discardPendingAttachments(): void {
    const pending = this.pendingAttachments();
    this.pendingAttachments.set([]);
    for (const attachment of pending) this.api.deletePendingAttachment(attachment.id).subscribe();
  }

  private showNotification(message: ChatMessage): void {
    this.showSystemNotification(
      `Message from ${message.sender.displayName}`,
      message.content || 'Sent an attachment',
      `connecthub-conversation-${message.conversationId}`,
      message.conversationId,
    );
  }

  private async registerNotificationServiceWorker(): Promise<void> {
    if (!('serviceWorker' in navigator)) return;
    this.pushNotificationsEnabled.set(false);
    try {
      const registration = await navigator.serviceWorker.register('/notification-sw.js', { updateViaCache: 'none' });
      try { await registration.update(); } catch { /* Use the active worker if the update check is offline. */ }
      this.notificationRegistration = await navigator.serviceWorker.ready;
      navigator.serviceWorker.addEventListener('message', this.serviceWorkerMessageHandler);
      const subscription = await this.notificationRegistration.pushManager.getSubscription();
      if (subscription && Notification.permission === 'granted') {
        await firstValueFrom(this.api.savePushSubscription(subscription.toJSON()));
        this.pushNotificationsEnabled.set(true);
      }
    } catch (error) {
      this.pushNotificationsEnabled.set(false);
      this.pageError.set(error instanceof Error
        ? `Background push could not connect to the server: ${error.message}`
        : 'Background push could not connect to the server.');
    }
  }

  private decodeVapidKey(value: string): ArrayBuffer {
    const normalized = value.replace(/-/g, '+').replace(/_/g, '/');
    const raw = atob(normalized + '='.repeat((4 - normalized.length % 4) % 4));
    const bytes = new Uint8Array(raw.length);
    for (let index = 0; index < raw.length; index++) {
      bytes[index] = raw.charCodeAt(index);
    }
    return bytes.buffer;
  }

  private showSystemNotification(title: string, body: string, tag = 'connecthub-status', conversationId?: number): void {
    if (typeof Notification === 'undefined' || Notification.permission !== 'granted') return;
    const options: NotificationOptions = { body, tag, data: { conversationId } };
    if (this.notificationRegistration) {
      void this.notificationRegistration.showNotification(title, options).catch(() => {
        this.showPageNotification(title, options, conversationId);
      });
      return;
    }
    this.showPageNotification(title, options, conversationId);
  }

  private showPageNotification(title: string, options: NotificationOptions, conversationId?: number): void {
    try {
      const notification = new Notification(title, options);
      const notificationConversationId = conversationId ?? Number(options.data && (options.data as { conversationId?: number }).conversationId);
      if (Number.isFinite(notificationConversationId) && notificationConversationId > 0) {
        const notifications = this.pageNotifications.get(notificationConversationId) ?? new Set<Notification>();
        notifications.add(notification);
        this.pageNotifications.set(notificationConversationId, notifications);
        notification.onclose = () => {
          notifications.delete(notification);
          if (notifications.size === 0) this.pageNotifications.delete(notificationConversationId);
        };
      }
      notification.onclick = () => {
        window.focus();
        const conversation = this.conversations().find((item) => item.id === notificationConversationId);
        if (conversation) this.selectConversation(conversation);
        notification.close();
      };
    } catch {
      // The browser may revoke notification support while this page is open.
    }
  }

  private upsertConversation(conversation: ConversationSummary): void {
    this.conversations.update((current) => {
      const withoutDuplicate = current.filter((item) => item.id !== conversation.id);
      return [conversation, ...withoutDuplicate];
    });
    this.ensureSubscribed(conversation.id);
  }

  private mergeMessages(current: ChatMessage[], incoming: ChatMessage[]): ChatMessage[] {
    const byId = new Map<number, ChatMessage>();
    for (const message of current) byId.set(message.id, message);
    for (const message of incoming) byId.set(message.id, message);
    return [...byId.values()].sort((first, second) =>
      Date.parse(first.sentAt) - Date.parse(second.sentAt) || first.id - second.id);
  }

  private scrollToLatest(): void {
    setTimeout(() => {
      const messageList = document.querySelector<HTMLElement>('.message-list');
      if (messageList) messageList.scrollTop = messageList.scrollHeight;
    });
  }
}
