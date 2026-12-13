package com.connecthub.websocket;

import com.connecthub.conversation.ConversationRepository;
import com.connecthub.user.AppUser;
import com.connecthub.user.AppUserRepository;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.MessageDeliveryException;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
public class StompJwtInterceptor implements ChannelInterceptor {

    private static final Pattern SEND_DESTINATION = Pattern.compile(
            "^/app/conversations/(\\d+)/(?:send|read|messages/\\d+/reactions)$");
    private static final Pattern CONVERSATION_TOPIC = Pattern.compile("^/topic/conversations/(\\d+)$");

    private final JwtDecoder jwtDecoder;
    private final AppUserRepository users;
    private final ConversationRepository conversations;

    public StompJwtInterceptor(
            JwtDecoder jwtDecoder,
            AppUserRepository users,
            ConversationRepository conversations
    ) {
        this.jwtDecoder = jwtDecoder;
        this.users = users;
        this.conversations = conversations;
    }

    @Override
    public Message<?> preSend(Message<?> message, MessageChannel channel) {
        StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
        if (accessor == null || accessor.getCommand() == null) {
            return message;
        }

        if (accessor.getCommand() == StompCommand.CONNECT) {
            authenticate(message, accessor);
        } else if (accessor.getCommand() == StompCommand.SEND) {
            authorizeDestination(message, accessor, SEND_DESTINATION);
        } else if (accessor.getCommand() == StompCommand.SUBSCRIBE) {
            String destination = accessor.getDestination();
            if (!"/user/queue/presence".equals(destination)) {
                authorizeDestination(message, accessor, CONVERSATION_TOPIC);
            } else {
                requirePrincipal(accessor);
            }
        }
        return message;
    }

    private void authenticate(Message<?> message, StompHeaderAccessor accessor) {
        String authorization = accessor.getFirstNativeHeader("Authorization");
        if (authorization == null || !authorization.startsWith("Bearer ")) {
            throw new MessageDeliveryException(message, "A bearer token is required to connect.");
        }

        try {
            Jwt jwt = jwtDecoder.decode(authorization.substring(7));
            AppUser user = users.findByEmail(jwt.getSubject())
                    .orElseThrow(() -> new AccessDeniedException("Account no longer exists."));
            accessor.setUser(new ConnectHubPrincipal(user.getId(), user.getEmail()));
        } catch (JwtException | IllegalArgumentException exception) {
            throw new MessageDeliveryException(message, "The STOMP bearer token is invalid or expired.", exception);
        }
    }

    private void authorizeDestination(
            Message<?> message,
            StompHeaderAccessor accessor,
            Pattern allowedPattern
    ) {
        ConnectHubPrincipal principal = requirePrincipal(accessor);
        String destination = accessor.getDestination();
        Matcher matcher = destination == null ? null : allowedPattern.matcher(destination);
        if (matcher == null || !matcher.matches()) {
            throw new AccessDeniedException("STOMP destination is not allowed.");
        }

        Long conversationId;
        try {
            conversationId = Long.valueOf(matcher.group(1));
        } catch (NumberFormatException exception) {
            throw new AccessDeniedException("Invalid conversation destination.");
        }
        if (!conversations.isMember(conversationId, principal.userId())) {
            throw new AccessDeniedException("You are not a participant in this conversation.");
        }
    }

    private ConnectHubPrincipal requirePrincipal(StompHeaderAccessor accessor) {
        if (accessor.getUser() instanceof ConnectHubPrincipal principal) {
            return principal;
        }
        throw new AccessDeniedException("STOMP authentication is required.");
    }
}
