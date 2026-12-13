package com.connecthub.conversation;

import com.connecthub.user.CurrentUserService;
import com.connecthub.message.MessageHistoryResponse;
import com.connecthub.message.MessageRequest;
import com.connecthub.message.MessageResponse;
import com.connecthub.message.MessageService;
import com.connecthub.push.PushService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/conversations")
public class ConversationController {

    private final CurrentUserService currentUsers;
    private final ConversationService conversations;
    private final MessageService messages;
    private final PushService push;

    public ConversationController(
            CurrentUserService currentUsers,
            ConversationService conversations,
            MessageService messages,
            PushService push
    ) {
        this.currentUsers = currentUsers;
        this.conversations = conversations;
        this.messages = messages;
        this.push = push;
    }

    @GetMapping
    public List<ConversationSummary> list(@AuthenticationPrincipal Jwt jwt) {
        return conversations.listFor(currentUsers.requireUser(jwt));
    }

    @PostMapping("/direct")
    public ResponseEntity<ConversationSummary> createDirect(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody DirectConversationRequest request
    ) {
        var result = conversations.createOrFindDirect(currentUsers.requireUser(jwt), request.userId());
        return ResponseEntity.status(result.created() ? HttpStatus.CREATED : HttpStatus.OK)
                .body(result.conversation());
    }

    @PostMapping("/group")
    public ResponseEntity<ConversationSummary> createGroup(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody GroupConversationRequest request
    ) {
        ConversationSummary conversation = conversations.createGroup(
                currentUsers.requireUser(jwt), request.name(), request.participantIds());
        return ResponseEntity.status(HttpStatus.CREATED).body(conversation);
    }

    @GetMapping("/{conversationId}/messages")
    public MessageHistoryResponse history(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long conversationId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        return messages.history(currentUsers.requireUser(jwt), conversationId, page, size);
    }

    @PostMapping("/{conversationId}/messages")
    public ResponseEntity<MessageResponse> sendMessage(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long conversationId,
            @Valid @RequestBody MessageRequest request
    ) {
        MessageResponse response = messages.send(
                currentUsers.requireUser(jwt), conversationId, request);
        push.notifyRecipient(response);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }
}
