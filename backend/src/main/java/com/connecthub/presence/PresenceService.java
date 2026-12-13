package com.connecthub.presence;

import com.connecthub.conversation.ConversationRepository;
import com.connecthub.user.AppUser;
import com.connecthub.user.AppUserRepository;
import com.connecthub.user.UserSummary;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;
import org.springframework.web.socket.messaging.SessionSubscribeEvent;

import java.security.Principal;
import java.time.Instant;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
public class PresenceService {

    private final ConcurrentMap<String, Set<String>> sessionsByEmail = new ConcurrentHashMap<>();
    private final AppUserRepository users;
    private final ConversationRepository conversations;
    private final SimpMessagingTemplate messaging;

    public PresenceService(
            AppUserRepository users,
            ConversationRepository conversations,
            SimpMessagingTemplate messaging
    ) {
        this.users = users;
        this.conversations = conversations;
        this.messaging = messaging;
    }

    public boolean isOnline(String email) {
        Set<String> sessions = sessionsByEmail.get(email);
        return sessions != null && !sessions.isEmpty();
    }

    @EventListener
    public void onSessionConnected(SessionConnectedEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Principal principal = accessor.getUser();
        String sessionId = accessor.getSessionId();
        if (principal == null || sessionId == null) {
            return;
        }

        AtomicBoolean becameOnline = new AtomicBoolean();
        sessionsByEmail.compute(principal.getName(), (email, currentSessions) -> {
            Set<String> sessions = currentSessions == null ? ConcurrentHashMap.newKeySet() : currentSessions;
            if (sessions.isEmpty()) {
                becameOnline.set(true);
            }
            sessions.add(sessionId);
            return sessions;
        });
        if (becameOnline.get()) {
            broadcastPresence(principal.getName(), true);
        }
    }

    @EventListener
    public void onSessionDisconnected(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Principal principal = accessor.getUser();
        String sessionId = accessor.getSessionId();
        if (principal == null || sessionId == null) {
            return;
        }

        AtomicBoolean becameOffline = new AtomicBoolean();
        sessionsByEmail.computeIfPresent(principal.getName(), (email, sessions) -> {
            sessions.remove(sessionId);
            if (sessions.isEmpty()) {
                becameOffline.set(true);
                return null;
            }
            return sessions;
        });
        if (becameOffline.get()) {
            broadcastPresence(principal.getName(), false);
        }
    }

    @EventListener
    public void onPresenceSubscribed(SessionSubscribeEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        Principal principal = accessor.getUser();
        if (principal == null || !"/user/queue/presence".equals(accessor.getDestination())) {
            return;
        }

        AppUser user = users.findByEmail(principal.getName()).orElse(null);
        if (user == null) {
            return;
        }
        conversations.findOtherParticipantEmails(user.getId()).stream()
                .distinct()
                .map(email -> users.findByEmail(email).orElse(null))
                .filter(participant -> participant != null)
                .forEach(participant -> {
                    boolean online = isOnline(participant.getEmail());
                    PresenceUpdate update = new PresenceUpdate(
                            UserSummary.from(participant, online), online, Instant.now());
                    messaging.convertAndSendToUser(principal.getName(), "/queue/presence", update);
                });
    }

    private void broadcastPresence(String email, boolean online) {
        AppUser user = users.findByEmail(email).orElse(null);
        if (user == null) {
            return;
        }

        PresenceUpdate update = new PresenceUpdate(UserSummary.from(user, online), online, Instant.now());
        conversations.findOtherParticipantEmails(user.getId()).stream()
                .distinct()
                .forEach(recipient -> messaging.convertAndSendToUser(recipient, "/queue/presence", update));
    }
}
