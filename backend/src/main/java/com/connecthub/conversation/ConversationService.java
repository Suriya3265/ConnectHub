package com.connecthub.conversation;

import com.connecthub.user.AppUser;
import com.connecthub.user.AppUserRepository;
import com.connecthub.user.UserSummary;
import com.connecthub.presence.PresenceService;
import com.connecthub.message.MessageRepository;
import com.connecthub.message.MessageReadReceiptRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ConversationService {

    private final ConversationRepository conversations;
    private final AppUserRepository users;
    private final PresenceService presence;
    private final MessageRepository messages;
    private final MessageReadReceiptRepository receipts;

    public ConversationService(
            ConversationRepository conversations,
            AppUserRepository users,
            PresenceService presence,
            MessageRepository messages,
            MessageReadReceiptRepository receipts
    ) {
        this.conversations = conversations;
        this.users = users;
        this.presence = presence;
        this.messages = messages;
        this.receipts = receipts;
    }

    @Transactional
    public DirectConversationResult createOrFindDirect(AppUser currentUser, Long otherUserId) {
        AppUser activeUser = users.findById(currentUser.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists."));
        if (activeUser.getId().equals(otherUserId)) {
            throw new IllegalArgumentException("You cannot start a conversation with yourself.");
        }

        AppUser otherUser = users.findById(otherUserId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "User not found."));
        Long firstId = Math.min(activeUser.getId(), otherUser.getId());
        Long secondId = Math.max(activeUser.getId(), otherUser.getId());

        return conversations.findByUserOne_IdAndUserTwo_Id(firstId, secondId)
                .map(existing -> new DirectConversationResult(toSummary(existing, activeUser.getId()), false))
                .orElseGet(() -> {
                    Conversation created = conversations.save(new Conversation(activeUser, otherUser));
                    return new DirectConversationResult(toSummary(created, activeUser.getId()), true);
                });
    }

    @Transactional(readOnly = true)
    public List<ConversationSummary> listFor(AppUser currentUser) {
        return conversations.findAllForUser(currentUser.getId()).stream()
                .map(conversation -> toSummary(conversation, currentUser.getId()))
                .toList();
    }

    @Transactional
    public ConversationSummary createGroup(AppUser creator, String name, List<Long> participantIds) {
        if (participantIds == null || participantIds.size() < 2 || participantIds.size() > 49) {
            throw new IllegalArgumentException("Choose between 2 and 49 other participants.");
        }
        var participants = new java.util.LinkedHashMap<Long, AppUser>();
        AppUser active = users.findById(creator.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Account no longer exists."));
        participants.put(active.getId(), active);
        for (Long id : participantIds) {
            if (id == null) continue;
            AppUser participant = users.findById(id)
                    .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "A selected participant was not found."));
            participants.put(id, participant);
        }
        if (participants.size() < 3) throw new IllegalArgumentException("A group chat needs you and at least two other people.");
        String normalizedName = name == null ? "" : name.trim();
        if (normalizedName.isBlank() || normalizedName.length() > 80) throw new IllegalArgumentException("Group name must be 1 to 80 characters.");
        Conversation created = conversations.save(new Conversation(normalizedName, new java.util.LinkedHashSet<>(participants.values())));
        return toSummary(created, active.getId());
    }

    @Transactional(readOnly = true)
    public Conversation requireMemberConversation(Long conversationId, Long userId) {
        Conversation conversation = conversations.findById(conversationId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Conversation not found."));
        if (!conversation.hasMember(userId)) {
            throw new AccessDeniedException("You are not a participant in this conversation.");
        }
        return conversation;
    }

    private ConversationSummary toSummary(Conversation conversation, Long currentUserId) {
        var participantSummaries = conversation.getParticipants().stream()
                .map(user -> UserSummary.from(user, presence.isOnline(user.getEmail()))).toList();
        return new ConversationSummary(
                conversation.getId(),
                UserSummary.from(
                        conversation.otherParticipant(currentUserId),
                        presence.isOnline(conversation.otherParticipant(currentUserId).getEmail())),
                conversation.getGroupName(),
                conversation.isGroup(),
                participantSummaries,
                receipts.countUnread(conversation.getId(), currentUserId),
                conversation.getCreatedAt(),
                conversation.getLastActivityAt()
        );
    }
}
