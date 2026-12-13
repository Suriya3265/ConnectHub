package com.connecthub.message;

import com.connecthub.user.UserSummary;

import java.time.Instant;
import java.util.List;

public record MessageResponse(
        Long id,
        Long conversationId,
        UserSummary sender,
        String content,
        Instant sentAt,
        Instant readAt,
        ReplyPreview replyTo,
        ReplyPreview forwardedFrom,
        List<Long> mentionedUserIds,
        List<AttachmentResponse> attachments,
        List<ReactionSummary> reactions
) {

    public static MessageResponse from(Message message, boolean senderOnline) {
        return from(message, senderOnline, List.of());
    }

    public static MessageResponse from(Message message, boolean senderOnline, List<ReactionSummary> reactions) {
        return new MessageResponse(
                message.getId(),
                message.getConversation().getId(),
                UserSummary.from(message.getSender(), senderOnline),
                message.getContent(),
                message.getSentAt(),
                message.getReadAt(),
                message.getReplyTo() == null ? null : new ReplyPreview(
                        message.getReplyTo().getId(), message.getReplyTo().getContent(),
                        UserSummary.from(message.getReplyTo().getSender())),
                message.getForwardedFrom() == null ? null : new ReplyPreview(
                        message.getForwardedFrom().getId(), message.getForwardedFrom().getContent(),
                        UserSummary.from(message.getForwardedFrom().getSender())),
                List.copyOf(message.getMentionedUserIds()),
                message.getAttachments().stream().map(AttachmentResponse::from).toList(),
                reactions
        );
    }
}
