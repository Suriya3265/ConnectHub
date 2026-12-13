package com.connecthub.websocket;

import com.connecthub.message.MessageRequest;
import com.connecthub.message.MessageResponse;
import com.connecthub.message.MessageService;
import com.connecthub.message.MessageReactionService;
import com.connecthub.message.ReactionRequest;
import com.connecthub.message.ReactionUpdate;
import com.connecthub.message.MessageReceiptUpdate;
import com.connecthub.message.MessageReceiptService;
import com.connecthub.message.ReadReceiptRequest;
import com.connecthub.user.AppUser;
import com.connecthub.user.AppUserRepository;
import com.connecthub.push.PushService;
import jakarta.validation.Valid;
import org.springframework.messaging.handler.annotation.DestinationVariable;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Controller;

@Controller
public class StompChatController {

    private final AppUserRepository users;
    private final MessageService messages;
    private final SimpMessagingTemplate messaging;
    private final MessageReactionService reactions;
    private final PushService push;
    private final MessageReceiptService receipts;

    public StompChatController(AppUserRepository users, MessageService messages, SimpMessagingTemplate messaging,
                               MessageReactionService reactions, PushService push, MessageReceiptService receipts) {
        this.users = users;
        this.messages = messages;
        this.messaging = messaging;
        this.reactions = reactions;
        this.push = push;
        this.receipts = receipts;
    }

    @MessageMapping("/conversations/{conversationId}/send")
    public void send(
            @DestinationVariable Long conversationId,
            @Valid @Payload MessageRequest request,
            ConnectHubPrincipal principal
    ) {
        AppUser sender = users.findByEmail(principal.getName())
                .orElseThrow(() -> new AccessDeniedException("Account no longer exists."));
        MessageResponse response = messages.send(sender, conversationId, request);
        messaging.convertAndSend("/topic/conversations/" + conversationId, response);
        push.notifyRecipient(response);
    }

    @MessageMapping("/conversations/{conversationId}/read")
    public void markRead(
            @DestinationVariable Long conversationId,
            @Valid @Payload ReadReceiptRequest request,
            ConnectHubPrincipal principal
    ) {
        AppUser reader = users.findByEmail(principal.getName())
                .orElseThrow(() -> new AccessDeniedException("Account no longer exists."));
        MessageReceiptUpdate update = receipts.markRead(reader, conversationId, request.throughMessageId());
        if (update != null) {
            messaging.convertAndSend("/topic/conversations/" + conversationId, update);
        }
    }

    @MessageMapping("/conversations/{conversationId}/messages/{messageId}/reactions")
    public void toggleReaction(
            @DestinationVariable("conversationId") Long conversationId,
            @DestinationVariable("messageId") Long messageId,
            @Valid @Payload ReactionRequest request,
            ConnectHubPrincipal principal
    ) {
        AppUser sender = users.findByEmail(principal.getName())
                .orElseThrow(() -> new AccessDeniedException("Account no longer exists."));
        ReactionUpdate update = reactions.toggle(sender, conversationId, messageId, request.emoji());
        messaging.convertAndSend("/topic/conversations/" + conversationId, update);
    }
}
