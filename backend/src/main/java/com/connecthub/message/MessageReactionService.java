package com.connecthub.message;

import com.connecthub.conversation.Conversation;
import com.connecthub.conversation.ConversationService;
import com.connecthub.user.AppUser;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
public class MessageReactionService {
    private static final Set<String> ALLOWED_REACTIONS = Set.of("👍", "❤️", "😂", "😮", "😢", "🔥");

    private final MessageReactionRepository reactions;
    private final MessageRepository messages;
    private final ConversationService conversations;

    public MessageReactionService(
            MessageReactionRepository reactions,
            MessageRepository messages,
            ConversationService conversations
    ) {
        this.reactions = reactions;
        this.messages = messages;
        this.conversations = conversations;
    }

    @Transactional
    public ReactionUpdate toggle(AppUser user, Long conversationId, Long messageId, String emoji) {
        if (!ALLOWED_REACTIONS.contains(emoji)) {
            throw new IllegalArgumentException("Choose one of the available reactions.");
        }
        Conversation conversation = conversations.requireMemberConversation(conversationId, user.getId());
        Message message = messages.findByIdAndConversation_Id(messageId, conversationId)
                .orElseThrow(() -> new IllegalArgumentException("Message not found in this conversation."));

        var existing = reactions.findByMessage_IdAndUser_IdAndEmoji(messageId, user.getId(), emoji);
        if (existing.isPresent()) reactions.delete(existing.get());
        else reactions.save(new MessageReaction(message, user, emoji));
        reactions.flush();

        return ReactionUpdate.from(conversation.getId(), messageId, user.getId(),
                summarize(List.of(message), user.getId()).getOrDefault(messageId, List.of()));
    }

    @Transactional(readOnly = true)
    public Map<Long, List<ReactionSummary>> summarize(Collection<Message> messages, Long currentUserId) {
        if (messages.isEmpty()) return Map.of();
        List<Long> ids = messages.stream().map(Message::getId).toList();
        Map<Long, Map<String, ReactionAccumulator>> grouped = new LinkedHashMap<>();
        for (MessageReaction reaction : reactions.findByMessage_IdIn(ids)) {
            Map<String, ReactionAccumulator> byEmoji = grouped.computeIfAbsent(
                    reaction.getMessage().getId(), ignored -> new LinkedHashMap<>());
            ReactionAccumulator accumulator = byEmoji.computeIfAbsent(
                    reaction.getEmoji(), ignored -> new ReactionAccumulator(reaction.getEmoji()));
            accumulator.count++;
            if (reaction.getUser().getId().equals(currentUserId)) accumulator.reactedByCurrentUser = true;
        }

        Map<Long, List<ReactionSummary>> result = new LinkedHashMap<>();
        for (Long messageId : ids) {
            List<ReactionSummary> summaries = grouped.getOrDefault(messageId, Map.of()).values().stream()
                    .map(item -> new ReactionSummary(item.emoji, item.count, item.reactedByCurrentUser))
                    .sorted(Comparator.comparingLong(ReactionSummary::count).reversed())
                    .toList();
            result.put(messageId, summaries);
        }
        return result;
    }

    private static final class ReactionAccumulator {
        private final String emoji;
        private long count;
        private boolean reactedByCurrentUser;

        private ReactionAccumulator(String emoji) { this.emoji = emoji; }
    }
}
