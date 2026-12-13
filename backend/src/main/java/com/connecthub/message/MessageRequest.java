package com.connecthub.message;

import jakarta.validation.constraints.Size;

import java.util.List;

public record MessageRequest(
        @Size(max = 4000) String content,
        @Size(max = 5) List<Long> attachmentIds,
        Long replyToMessageId,
        @Size(max = 10) List<Long> mentionUserIds,
        Long forwardedFromMessageId
) {}
