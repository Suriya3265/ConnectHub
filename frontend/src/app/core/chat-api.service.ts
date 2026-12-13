import { HttpClient, HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { concatMap, from, map, toArray } from 'rxjs';
import { ChatAttachment, ChatMessage, ConversationSummary, MessageHistory, TranslationResponse, UserSummary } from './chat.models';

@Injectable({ providedIn: 'root' })
export class ChatApiService {
  private readonly http = inject(HttpClient);

  getPushPublicKey() {
    return this.http.get<{ enabled: boolean; publicKey: string | null }>('/api/push/public-key');
  }

  savePushSubscription(subscription: PushSubscriptionJSON) {
    return this.http.post<void>('/api/push/subscriptions', subscription);
  }

  removePushSubscription(endpoint: string) {
    return this.http.delete<void>('/api/push/subscriptions', { params: new HttpParams().set('endpoint', endpoint) });
  }

  searchUsers(query: string) {
    return this.http.get<UserSummary[]>('/api/users/search', {
      params: new HttpParams().set('query', query),
    });
  }

  updateProfile(displayName: string, bio: string) {
    return this.http.put<UserSummary>('/api/users/me', { displayName, bio });
  }

  listConversations() {
    return this.http.get<ConversationSummary[]>('/api/conversations');
  }

  createOrFindDirect(userId: number) {
    return this.http.post<ConversationSummary>('/api/conversations/direct', { userId });
  }

  createGroup(name: string, participantIds: number[]) {
    return this.http.post<ConversationSummary>('/api/conversations/group', { name, participantIds });
  }

  translateMessage(text: string, targetLanguage: string) {
    const chunks = this.splitTranslationChunks(text);
    return from(chunks).pipe(
      concatMap((chunk) => {
        const params = new HttpParams().set('q', chunk).set('langpair', `en|${targetLanguage}`);
        return this.http.get<TranslationResponse>('https://api.mymemory.translated.net/get', { params });
      }),
      map((result) => result.responseData?.translatedText ?? ''),
      toArray(),
      map((parts) => parts.join('')),
    );
  }

  private splitTranslationChunks(text: string): string[] {
    const words = text.match(/\S+\s*/gu) ?? [text];
    const chunks: string[] = [];
    let current = '';
    for (const word of words) {
      if (new TextEncoder().encode(word).length > 450) throw new Error('A single word is too long to translate.');
      if (current && new TextEncoder().encode(current + word).length > 450) {
        chunks.push(current);
        current = '';
      }
      current += word;
    }
    if (current) chunks.push(current);
    return chunks;
  }

  loadMessages(conversationId: number, page = 0, size = 50) {
    return this.http.get<MessageHistory>(`/api/conversations/${conversationId}/messages`, {
      params: new HttpParams().set('page', page).set('size', size),
    });
  }

  sendMessageRest(conversationId: number, content: string) {
    return this.http.post<ChatMessage>(`/api/conversations/${conversationId}/messages`, { content });
  }

  uploadAttachment(conversationId: number, file: File) {
    const body = new FormData();
    body.append('file', file);
    return this.http.post<ChatAttachment>(`/api/conversations/${conversationId}/attachments`, body);
  }

  downloadAttachment(url: string) {
    return this.http.get(url, { responseType: 'blob' });
  }

  deletePendingAttachment(id: number) {
    return this.http.delete<void>(`/api/attachments/${id}`);
  }
}
