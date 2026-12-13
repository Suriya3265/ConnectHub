package com.connecthub.message;

import com.connecthub.conversation.Conversation;
import com.connecthub.conversation.ConversationService;
import com.connecthub.user.AppUser;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

@Service
public class AttachmentService {
    private static final long MAX_SIZE = 5L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/jpeg", "image/png", "image/gif", "image/webp", "application/pdf", "text/plain");

    private final ChatAttachmentRepository attachments;
    private final ConversationService conversations;
    private final Path storageDirectory;

    public AttachmentService(
            ChatAttachmentRepository attachments,
            ConversationService conversations,
            @Value("${app.storage.upload-dir:./uploads}") String storageDirectory
    ) {
        this.attachments = attachments;
        this.conversations = conversations;
        this.storageDirectory = Path.of(storageDirectory).toAbsolutePath().normalize();
    }

    @Transactional
    public AttachmentResponse upload(AppUser uploader, Long conversationId, MultipartFile file) {
        Conversation conversation = conversations.requireMemberConversation(conversationId, uploader.getId());
        if (file == null || file.isEmpty()) throw new IllegalArgumentException("Choose a non-empty file.");
        if (file.getSize() > MAX_SIZE) throw new IllegalArgumentException("Attachments must be 5 MB or smaller.");

        String filename = safeFilename(file.getOriginalFilename());
        String contentType = file.getContentType() == null
                ? "application/octet-stream" : file.getContentType().toLowerCase(Locale.ROOT);
        if (filename.length() > 255) throw new IllegalArgumentException("Filename must be 255 characters or fewer.");
        if (!ALLOWED_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Allowed attachments: images, PDF, and plain text files.");
        }

        String storageKey = UUID.randomUUID().toString();
        Path target = storageDirectory.resolve(storageKey).normalize();
        if (!target.startsWith(storageDirectory)) throw new IllegalStateException("Invalid storage path.");
        try {
            Files.createDirectories(storageDirectory);
            file.transferTo(target);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not store the attachment.", exception);
        }

        try {
            ChatAttachment saved = attachments.save(new ChatAttachment(
                    conversation, uploader, storageKey, filename, contentType, file.getSize()));
            return AttachmentResponse.from(saved);
        } catch (RuntimeException exception) {
            deleteFile(target);
            throw exception;
        }
    }

    @Transactional
    public List<ChatAttachment> attachPending(List<Long> ids, AppUser uploader, Long conversationId) {
        if (ids == null || ids.isEmpty()) return List.of();
        if (ids.size() > 5 || ids.stream().distinct().count() != ids.size()) {
            throw new IllegalArgumentException("Choose up to five different attachments.");
        }
        List<ChatAttachment> pending = ids.stream()
                .map(id -> attachments.findByIdAndConversation_IdAndUploader_IdAndMessageIsNull(
                                id, conversationId, uploader.getId())
                        .orElseThrow(() -> new IllegalArgumentException("An attachment is invalid or already used.")))
                .toList();
        return pending;
    }

    @Transactional
    public List<ChatAttachment> copyForForward(Message source, AppUser sender, Conversation targetConversation) {
        List<Path> copiedFiles = new java.util.ArrayList<>();
        List<ChatAttachment> copies = new java.util.ArrayList<>();
        try {
            for (ChatAttachment original : source.getAttachments()) {
                String storageKey = UUID.randomUUID().toString();
                Path sourcePath = storageDirectory.resolve(original.getStorageKey()).normalize();
                Path targetPath = storageDirectory.resolve(storageKey).normalize();
                if (!sourcePath.startsWith(storageDirectory) || !Files.isRegularFile(sourcePath)) {
                    throw new IOException("The source attachment is unavailable.");
                }
                Files.copy(sourcePath, targetPath);
                copiedFiles.add(targetPath);
                copies.add(attachments.save(new ChatAttachment(targetConversation, sender, storageKey,
                        original.getOriginalFilename(), original.getContentType(), original.getSizeBytes())));
            }
            return copies;
        } catch (IOException | RuntimeException exception) {
            copiedFiles.forEach(this::deleteFile);
            if (exception instanceof RuntimeException runtimeException) throw runtimeException;
            throw new IllegalStateException("Could not forward the message attachments.", exception);
        }
    }

    @Transactional(readOnly = true)
    public DownloadedAttachment download(AppUser user, Long attachmentId) {
        ChatAttachment attachment = attachments.findById(attachmentId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment not found."));
        conversations.requireMemberConversation(attachment.getConversation().getId(), user.getId());
        if (attachment.getMessage() == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment is not part of a sent message.");
        }
        Path file = storageDirectory.resolve(attachment.getStorageKey()).normalize();
        if (!file.startsWith(storageDirectory) || !Files.isRegularFile(file)) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Attachment file is missing.");
        }
        return new DownloadedAttachment(new FileSystemResource(file), attachment.getOriginalFilename(),
                attachment.getContentType());
    }

    @Transactional
    public void deletePending(AppUser user, Long attachmentId) {
        ChatAttachment attachment = attachments.findByIdAndUploader_IdAndMessageIsNull(
                        attachmentId, user.getId())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Pending attachment not found."));
        attachments.delete(attachment);
        deleteFile(storageDirectory.resolve(attachment.getStorageKey()).normalize());
    }

    private String safeFilename(String original) {
        if (original == null || original.isBlank()) return "attachment";
        String normalized = original.replace('\\', '/');
        String basename = normalized.substring(normalized.lastIndexOf('/') + 1).trim();
        return basename.isBlank() ? "attachment" : basename;
    }

    private void deleteFile(Path path) {
        try { Files.deleteIfExists(path); } catch (IOException ignored) { }
    }

    public record DownloadedAttachment(Resource resource, String filename, String contentType) {}
}
