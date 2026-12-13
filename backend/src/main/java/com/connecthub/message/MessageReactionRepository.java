package com.connecthub.message;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface MessageReactionRepository extends JpaRepository<MessageReaction, Long> {
    Optional<MessageReaction> findByMessage_IdAndUser_IdAndEmoji(Long messageId, Long userId, String emoji);
    List<MessageReaction> findByMessage_IdIn(Collection<Long> messageIds);
}
