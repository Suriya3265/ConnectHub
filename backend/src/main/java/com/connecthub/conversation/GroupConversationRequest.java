package com.connecthub.conversation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;
import java.util.List;

public record GroupConversationRequest(
        @NotBlank @Size(max = 80) String name,
        @NotEmpty @Size(min = 2, max = 49) List<Long> participantIds
) {}
