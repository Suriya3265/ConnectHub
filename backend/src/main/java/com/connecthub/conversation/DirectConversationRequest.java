package com.connecthub.conversation;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record DirectConversationRequest(@NotNull @Positive Long userId) {}
