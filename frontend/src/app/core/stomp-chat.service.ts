import { Injectable, inject, signal } from '@angular/core';
import { Client, IMessage, StompSubscription } from '@stomp/stompjs';
import { AuthService } from './auth.service';
import { ChatEvent, ChatSendRequest, PresenceUpdate } from './chat.models';
import { webSocketUrl } from './runtime-config';

@Injectable({ providedIn: 'root' })
export class StompChatService {
  private readonly auth = inject(AuthService);
  private client: Client | null = null;
  private readonly subscriptions = new Map<number, StompSubscription>();
  private readonly messageHandlers = new Map<number, (event: ChatEvent) => void>();
  private readonly pendingReadReceipts = new Map<number, number>();
  private presenceSubscription: StompSubscription | null = null;

  readonly connected = signal(false);
  readonly error = signal('');
  readonly onlineUserIds = signal<ReadonlySet<number>>(new Set<number>());
  readonly presenceByUserId = signal<ReadonlyMap<number, boolean>>(new Map<number, boolean>());

  connect(): void {
    if (this.client?.active || this.client?.connected) return;
    const token = this.auth.token;
    if (!token) return;

    const protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
    this.client = new Client({
      brokerURL: webSocketUrl() ?? `${protocol}//${window.location.host}/ws`,
      connectHeaders: { Authorization: `Bearer ${token}` },
      reconnectDelay: 4000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        this.connected.set(true);
        this.error.set('');
        this.subscribePresence();
        for (const [conversationId, handler] of this.messageHandlers) {
          this.subscribeConversationNow(conversationId, handler);
        }
        for (const [conversationId, throughMessageId] of this.pendingReadReceipts) {
          this.publishReadReceipt(conversationId, throughMessageId);
        }
      },
      onWebSocketClose: () => {
        this.connected.set(false);
        this.subscriptions.clear();
        this.presenceSubscription = null;
        this.onlineUserIds.set(new Set<number>());
        this.presenceByUserId.set(new Map<number, boolean>());
      },
      onStompError: (frame) => {
        this.error.set(frame.headers['message'] || 'The real-time connection was rejected.');
      },
      onWebSocketError: () => {
        this.error.set('Real-time connection unavailable. Reconnecting…');
      },
    });
    this.client.activate();
  }

  subscribeConversation(conversationId: number, handler: (event: ChatEvent) => void): () => void {
    this.messageHandlers.set(conversationId, handler);
    if (this.connected()) {
      this.subscribeConversationNow(conversationId, handler);
    }
    return () => {
      this.messageHandlers.delete(conversationId);
      this.subscriptions.get(conversationId)?.unsubscribe();
      this.subscriptions.delete(conversationId);
    };
  }

  sendMessage(conversationId: number, request: ChatSendRequest): boolean {
    if (!this.client?.connected) return false;
    this.client.publish({
      destination: `/app/conversations/${conversationId}/send`,
      body: JSON.stringify(request),
    });
    return true;
  }

  sendReaction(conversationId: number, messageId: number, emoji: string): boolean {
    if (!this.client?.connected) return false;
    this.client.publish({
      destination: `/app/conversations/${conversationId}/messages/${messageId}/reactions`,
      body: JSON.stringify({ emoji }),
    });
    return true;
  }

  markRead(conversationId: number, throughMessageId: number): boolean {
    const pending = this.pendingReadReceipts.get(conversationId) ?? 0;
    this.pendingReadReceipts.set(conversationId, Math.max(pending, throughMessageId));
    if (!this.client?.connected) return false;
    this.publishReadReceipt(conversationId, throughMessageId);
    return true;
  }

  private publishReadReceipt(conversationId: number, throughMessageId: number): void {
    if (!this.client?.connected) return;
    this.client.publish({
      destination: `/app/conversations/${conversationId}/read`,
      body: JSON.stringify({ throughMessageId }),
    });
  }

  disconnect(): void {
    const activeClient = this.client;
    this.client = null;
    this.connected.set(false);
    this.subscriptions.clear();
    this.messageHandlers.clear();
    this.pendingReadReceipts.clear();
    this.presenceSubscription = null;
    this.onlineUserIds.set(new Set<number>());
    this.presenceByUserId.set(new Map<number, boolean>());
    if (activeClient) void activeClient.deactivate();
  }

  private subscribeConversationNow(
    conversationId: number,
    handler: (event: ChatEvent) => void,
  ): void {
    if (!this.client?.connected || this.subscriptions.has(conversationId)) return;
    const subscription = this.client.subscribe(
      `/topic/conversations/${conversationId}`,
      (frame: IMessage) => {
        try {
          const event = JSON.parse(frame.body) as ChatEvent;
          if (event.eventType === 'receipt' && event.readerUserId === this.auth.user()?.id) {
            const pending = this.pendingReadReceipts.get(conversationId) ?? 0;
            if (event.throughMessageId >= pending) this.pendingReadReceipts.delete(conversationId);
          }
          handler(event);
        } catch {
          this.error.set('Received an unreadable message from the server.');
        }
      },
    );
    this.subscriptions.set(conversationId, subscription);
  }

  private subscribePresence(): void {
    if (!this.client?.connected || this.presenceSubscription) return;
    this.presenceSubscription = this.client.subscribe('/user/queue/presence', (frame: IMessage) => {
      try {
        const update = JSON.parse(frame.body) as PresenceUpdate;
        this.onlineUserIds.update((current) => {
          const next = new Set(current);
          if (update.online) next.add(update.user.id);
          else next.delete(update.user.id);
          return next;
        });
        this.presenceByUserId.update((current) => {
          const next = new Map(current);
          next.set(update.user.id, update.online);
          return next;
        });
      } catch {
        this.error.set('Received an unreadable presence update.');
      }
    });
  }
}
