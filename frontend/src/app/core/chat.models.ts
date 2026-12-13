export interface UserSummary {
  id: number;
  displayName: string;
  email: string;
  online: boolean;
  bio: string;
}

export interface ConversationSummary {
  id: number;
  otherParticipant: UserSummary;
  groupName: string | null;
  group: boolean;
  participants: UserSummary[];
  unreadCount: number;
  createdAt: string;
  lastActivityAt: string;
}

export interface ChatMessage {
  eventType?: undefined;
  id: number;
  conversationId: number;
  sender: UserSummary;
  content: string;
  sentAt: string;
  readAt: string | null;
  replyTo: ReplyPreview | null;
  forwardedFrom: ReplyPreview | null;
  mentionedUserIds: number[];
  attachments: ChatAttachment[];
  reactions: ReactionSummary[];
}

export interface ReplyPreview {
  id: number;
  content: string;
  sender: UserSummary;
}

export interface ReactionSummary {
  emoji: string;
  count: number;
  reactedByCurrentUser: boolean;
}

export interface ReactionUpdate {
  eventType: 'reaction';
  conversationId: number;
  messageId: number;
  actorUserId: number;
  reactions: ReactionSummary[];
}

export interface MessageReceiptUpdate {
  eventType: 'receipt';
  conversationId: number;
  readerUserId: number;
  throughMessageId: number;
  readAt: string | null;
}

export type ChatEvent = ChatMessage | ReactionUpdate | MessageReceiptUpdate;

export interface ChatAttachment {
  id: number;
  filename: string;
  contentType: string;
  sizeBytes: number;
  downloadUrl: string;
}

export interface ChatSendRequest {
  content: string;
  attachmentIds: number[];
  replyToMessageId: number | null;
  mentionUserIds: number[];
  forwardedFromMessageId: number | null;
}

export interface MessageHistory {
  conversationId: number;
  page: number;
  size: number;
  hasMore: boolean;
  messages: ChatMessage[];
}

export interface TranslationResponse { responseData: { translatedText: string }; responseStatus: number; }

export interface PresenceUpdate {
  user: UserSummary;
  online: boolean;
  changedAt: string;
}
