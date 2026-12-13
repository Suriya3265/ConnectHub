package com.connecthub.conversation;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ConversationRepository extends JpaRepository<Conversation, Long> {

    Optional<Conversation> findByUserOne_IdAndUserTwo_Id(Long userOneId, Long userTwoId);

    @Query("""
            select case when count(conversation) > 0 then true else false end
            from Conversation conversation
            where conversation.id = :conversationId
              and (conversation.userOne.id = :userId or conversation.userTwo.id = :userId
                   or exists (select member.id from Conversation memberConversation join memberConversation.members member
                              where memberConversation.id = conversation.id and member.id = :userId))
            """)
    boolean isMember(@Param("conversationId") Long conversationId, @Param("userId") Long userId);

    @Query("""
            select conversation from Conversation conversation
            where conversation.userOne.id = :userId or conversation.userTwo.id = :userId
               or exists (select member.id from Conversation memberConversation join memberConversation.members member
                          where memberConversation.id = conversation.id and member.id = :userId)
            order by conversation.lastActivityAt desc, conversation.id desc
            """)
    List<Conversation> findAllForUser(@Param("userId") Long userId);

    @Query("""
            select member.email
            from Conversation conversation join conversation.members member
            where member.id <> :userId
              and exists (select currentMember.id from Conversation currentConversation join currentConversation.members currentMember
                          where currentConversation.id = conversation.id and currentMember.id = :userId)
            """)
    List<String> findOtherParticipantEmails(@Param("userId") Long userId);
}
