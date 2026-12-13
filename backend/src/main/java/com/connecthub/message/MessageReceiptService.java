package com.connecthub.message;

import com.connecthub.conversation.ConversationService;
import com.connecthub.user.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.http.HttpStatus;

import java.time.Instant;

@Service
public class MessageReceiptService {
    private final MessageRepository messages;
    private final ConversationService conversations;
    private final MessageReadReceiptRepository readReceipts;

    public MessageReceiptService(MessageRepository messages, ConversationService conversations,
                                 MessageReadReceiptRepository readReceipts) {
        this.messages = messages;
        this.conversations = conversations;
        this.readReceipts = readReceipts;
    }

    @Transactional
    public MessageReceiptUpdate markRead(AppUser reader, Long conversationId, Long throughMessageId) {
        conversations.requireMemberConversation(conversationId, reader.getId());
        Message marker = messages.findByIdAndConversation_Id(throughMessageId, conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found."));
        Instant readAt = Instant.now();
        int changed;
        Instant visibleReadAt = readAt;
        if (conversations.requireMemberConversation(conversationId, reader.getId()).isGroup()) {
            var incoming = messages.findByConversation_IdAndSender_IdNotAndIdLessThanEqual(
                    conversationId, reader.getId(), throughMessageId).stream()
                    .toList();
            var pending = incoming.stream()
                    .filter(message -> !readReceipts.existsByMessage_IdAndReader_Id(message.getId(), reader.getId()))
                    .map(message -> new MessageReadReceipt(message, reader, readAt)).toList();
            readReceipts.saveAll(pending);
            changed = pending.size();
            int otherParticipants = conversations.requireMemberConversation(conversationId, reader.getId()).getParticipants().size() - 1;
            boolean allHaveRead = !incoming.isEmpty() && incoming.stream()
                    .allMatch(message -> readReceipts.countByMessage_Id(message.getId()) >= otherParticipants);
            if (allHaveRead) incoming.forEach(message -> message.markRead(readAt));
            else visibleReadAt = null;
        } else {
            changed = messages.markIncomingMessagesRead(conversationId, reader.getId(), throughMessageId, readAt);
        }
        return MessageReceiptUpdate.read(conversationId, reader.getId(), throughMessageId, visibleReadAt);
    }
}
