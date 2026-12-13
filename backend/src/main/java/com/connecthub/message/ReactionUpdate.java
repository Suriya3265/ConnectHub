package com.connecthub.message;

import java.util.List;

public record ReactionUpdate(
        String eventType,
        Long conversationId,
        Long messageId,
        Long actorUserId,
        List<ReactionSummary> reactions
) {
    public static ReactionUpdate from(Long conversationId, Long messageId, Long actorUserId,
                                      List<ReactionSummary> reactions) {
        return new ReactionUpdate("reaction", conversationId, messageId, actorUserId, reactions);
    }
}
