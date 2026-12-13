package com.connecthub.message;

import java.util.List;

public record MessageHistoryResponse(
        Long conversationId,
        int page,
        int size,
        boolean hasMore,
        List<MessageResponse> messages
) {}
