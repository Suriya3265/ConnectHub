package com.connecthub.message;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ChatAttachmentRepository extends JpaRepository<ChatAttachment, Long> {
    Optional<ChatAttachment> findByIdAndConversation_IdAndUploader_IdAndMessageIsNull(
            Long id, Long conversationId, Long uploaderId);

    Optional<ChatAttachment> findByIdAndUploader_IdAndMessageIsNull(Long id, Long uploaderId);
}
