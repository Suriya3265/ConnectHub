package com.connecthub.message;

import com.connecthub.conversation.Conversation;
import com.connecthub.conversation.ConversationService;
import com.connecthub.user.AppUser;
import com.connecthub.user.AppUserRepository;
import com.connecthub.presence.PresenceService;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.LinkedHashSet;

@Service
public class MessageService {

    private static final int MAX_PAGE_SIZE = 50;

    private final MessageRepository messages;
    private final ConversationService conversations;
    private final AppUserRepository users;
    private final PresenceService presence;
    private final AttachmentService attachmentService;
    private final MessageReactionService reactionService;

    public MessageService(
            MessageRepository messages,
            ConversationService conversations,
            AppUserRepository users,
            PresenceService presence,
            AttachmentService attachmentService,
            MessageReactionService reactionService
    ) {
        this.messages = messages;
        this.conversations = conversations;
        this.users = users;
        this.presence = presence;
        this.attachmentService = attachmentService;
        this.reactionService = reactionService;
    }

    @Transactional(readOnly = true)
    public MessageHistoryResponse history(AppUser currentUser, Long conversationId, int page, int size) {
        conversations.requireMemberConversation(conversationId, currentUser.getId());
        if (page < 0) {
            throw new IllegalArgumentException("Page must be zero or greater.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new IllegalArgumentException("Page size must be between 1 and 50.");
        }

        Page<Message> result = messages.findByConversation_IdOrderBySentAtDescIdDesc(
                conversationId,
                PageRequest.of(page, size, Sort.unsorted()));
        List<Message> chronological = new ArrayList<>(result.getContent());
        Collections.reverse(chronological);
        var reactionSummaries = reactionService.summarize(chronological, currentUser.getId());

        return new MessageHistoryResponse(
                conversationId,
                page,
                size,
                result.hasNext(),
                chronological.stream()
                        .map(message -> MessageResponse.from(
                                message,
                                presence.isOnline(message.getSender().getEmail()),
                                reactionSummaries.getOrDefault(message.getId(), List.of())))
                        .toList()
        );
    }

    @Transactional
    public MessageResponse send(AppUser currentUser, Long conversationId, MessageRequest request) {
        Conversation conversation = conversations.requireMemberConversation(conversationId, currentUser.getId());
        String content = request.content() == null ? "" : request.content().trim();
        List<Long> attachmentIds = request.attachmentIds() == null ? List.of() : request.attachmentIds();
        Message forwardedFrom = null;
        if (request.forwardedFromMessageId() != null) {
            if (!attachmentIds.isEmpty()) throw new IllegalArgumentException("Forwarded messages copy their original attachments.");
            forwardedFrom = messages.findById(request.forwardedFromMessageId())
                    .orElseThrow(() -> new IllegalArgumentException("Message to forward was not found."));
            conversations.requireMemberConversation(forwardedFrom.getConversation().getId(), currentUser.getId());
            if (forwardedFrom.getConversation().getId().equals(conversationId)) {
                throw new IllegalArgumentException("Choose a different conversation to forward this message.");
            }
            content = forwardedFrom.getContent();
        }
        if (content.isEmpty() && attachmentIds.isEmpty()
                && (forwardedFrom == null || forwardedFrom.getAttachments().isEmpty())) {
            throw new IllegalArgumentException("Add a message or attachment.");
        }

        Message replyTo = null;
        if (request.replyToMessageId() != null) {
            replyTo = messages.findByIdAndConversation_Id(request.replyToMessageId(), conversationId)
                    .orElseThrow(() -> new IllegalArgumentException("The message being replied to was not found."));
        }

        LinkedHashSet<Long> mentions = new LinkedHashSet<>(
                request.mentionUserIds() == null ? List.of() : request.mentionUserIds());
        if (mentions.stream().anyMatch(id -> id == null || id.equals(currentUser.getId())
                || !conversation.hasMember(id))) {
            throw new IllegalArgumentException("A mentioned user is not a participant in this conversation.");
        }

        AppUser sender = users.findById(currentUser.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists."));

        conversation.touch();
        Message message = new Message(conversation, sender, content, replyTo, forwardedFrom, mentions);
        attachmentService.attachPending(attachmentIds, sender, conversationId)
                .forEach(message::addAttachment);
        if (forwardedFrom != null) {
            attachmentService.copyForForward(forwardedFrom, sender, conversation).forEach(message::addAttachment);
        }
        Message savedMessage = messages.saveAndFlush(message);
        return MessageResponse.from(savedMessage, presence.isOnline(sender.getEmail()));
    }
}
