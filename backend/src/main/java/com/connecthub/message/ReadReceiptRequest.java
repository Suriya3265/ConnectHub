package com.connecthub.message;

import jakarta.validation.constraints.NotNull;

public record ReadReceiptRequest(@NotNull Long throughMessageId) {}
