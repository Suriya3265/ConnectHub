package com.connecthub.conversation;

import java.time.Instant;
import java.util.List;
import com.connecthub.user.UserSummary;

public record ConversationSummary(
        Long id,
        UserSummary otherParticipant,
        String groupName,
        boolean group,
        List<UserSummary> participants,
        long unreadCount,
        Instant createdAt,
        Instant lastActivityAt
) {}
