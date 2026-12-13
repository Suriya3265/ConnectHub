package com.connecthub.message;

public record AttachmentResponse(Long id, String filename, String contentType, long sizeBytes, String downloadUrl) {
    public static AttachmentResponse from(ChatAttachment attachment) {
        return new AttachmentResponse(
                attachment.getId(), attachment.getOriginalFilename(), attachment.getContentType(),
                attachment.getSizeBytes(), "/api/attachments/" + attachment.getId() + "/download");
    }
}
