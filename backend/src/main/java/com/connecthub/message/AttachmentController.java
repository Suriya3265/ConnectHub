package com.connecthub.message;

import com.connecthub.user.CurrentUserService;
import jakarta.validation.constraints.NotNull;
import org.springframework.core.io.Resource;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
public class AttachmentController {
    private final CurrentUserService currentUsers;
    private final AttachmentService attachments;

    public AttachmentController(CurrentUserService currentUsers, AttachmentService attachments) {
        this.currentUsers = currentUsers;
        this.attachments = attachments;
    }

    @PostMapping("/api/conversations/{conversationId}/attachments")
    public ResponseEntity<AttachmentResponse> upload(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long conversationId,
            @RequestParam("file") @NotNull MultipartFile file
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(
                attachments.upload(currentUsers.requireUser(jwt), conversationId, file));
    }

    @GetMapping("/api/attachments/{attachmentId}/download")
    public ResponseEntity<Resource> download(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long attachmentId
    ) {
        AttachmentService.DownloadedAttachment file = attachments.download(
                currentUsers.requireUser(jwt), attachmentId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.resource());
    }

    @DeleteMapping("/api/attachments/{attachmentId}")
    public ResponseEntity<Void> deletePending(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long attachmentId
    ) {
        attachments.deletePending(currentUsers.requireUser(jwt), attachmentId);
        return ResponseEntity.noContent().build();
    }
}
