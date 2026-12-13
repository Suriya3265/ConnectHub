package com.connecthub.message;

public record ReactionSummary(String emoji, long count, boolean reactedByCurrentUser) {}
