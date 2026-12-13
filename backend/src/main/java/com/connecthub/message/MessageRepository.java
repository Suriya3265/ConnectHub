package com.connecthub.message;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageRepository extends JpaRepository<Message, Long> {

    Page<Message> findByConversation_IdOrderBySentAtDescIdDesc(Long conversationId, Pageable pageable);

    java.util.Optional<Message> findByIdAndConversation_Id(Long id, Long conversationId);

    java.util.List<Message> findByConversation_IdAndSender_IdNotAndIdLessThanEqual(
            Long conversationId, Long senderId, Long throughMessageId);

    long countByConversation_IdAndSender_IdNotAndReadAtIsNull(Long conversationId, Long senderId);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("""
            update Message message
            set message.readAt = :readAt
            where message.conversation.id = :conversationId
              and message.sender.id <> :readerId
              and message.id <= :throughMessageId
              and message.readAt is null
            """)
    int markIncomingMessagesRead(
            @Param("conversationId") Long conversationId,
            @Param("readerId") Long readerId,
            @Param("throughMessageId") Long throughMessageId,
            @Param("readAt") java.time.Instant readAt
    );
}
