package com.connecthub.message;

import com.connecthub.user.UserSummary;

public record ReplyPreview(Long id, String content, UserSummary sender) {}
