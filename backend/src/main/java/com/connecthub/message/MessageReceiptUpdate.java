package com.connecthub.message;

import java.time.Instant;

public record MessageReceiptUpdate(
        String eventType,
        Long conversationId,
        Long readerUserId,
        Long throughMessageId,
        Instant readAt
) {
    public static MessageReceiptUpdate read(Long conversationId, Long readerUserId, Long throughMessageId,
                                            Instant readAt) {
        return new MessageReceiptUpdate("receipt", conversationId, readerUserId, throughMessageId, readAt);
    }
}
