package com.connecthub.message;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface MessageReadReceiptRepository extends JpaRepository<MessageReadReceipt, Long> {
    boolean existsByMessage_IdAndReader_Id(Long messageId, Long readerId);
    long countByMessage_Id(Long messageId);

    @Query("""
            select count(message) from Message message
            where message.conversation.id = :conversationId
              and message.sender.id <> :readerId
              and not exists (select receipt.id from MessageReadReceipt receipt
                              where receipt.message.id = message.id and receipt.reader.id = :readerId)
              and (message.conversation.groupName is not null or message.readAt is null)
            """)
    long countUnread(@Param("conversationId") Long conversationId, @Param("readerId") Long readerId);
}
