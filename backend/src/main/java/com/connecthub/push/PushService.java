package com.connecthub.push;

import com.connecthub.conversation.ConversationRepository;
import com.connecthub.message.MessageResponse;
import com.connecthub.user.AppUser;
import nl.martijndwars.webpush.Notification;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.Security;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.apache.http.HttpResponse;

@Service
public class PushService {
    private static final Logger log = LoggerFactory.getLogger(PushService.class);
    private final PushSubscriptionRepository subscriptions;
    private final ConversationRepository conversations;
    private final String publicKey;
    private final String privateKey;
    private final String subject;

    public PushService(PushSubscriptionRepository subscriptions, ConversationRepository conversations,
                       @Value("${app.push.vapid.public-key:}") String publicKey,
                       @Value("${app.push.vapid.private-key:}") String privateKey,
                       @Value("${app.push.vapid.subject:mailto:connecthub@localhost}") String subject) {
        this.subscriptions = subscriptions;
        this.conversations = conversations;
        this.publicKey = VapidKeyFormat.toUrlSafe(publicKey);
        this.privateKey = VapidKeyFormat.toUrlSafe(privateKey);
        this.subject = subject;
        if (Security.getProvider(BouncyCastleProvider.PROVIDER_NAME) == null) {
            Security.addProvider(new BouncyCastleProvider());
        }
    }

    public PushPublicKeyResponse publicKey() {
        return new PushPublicKeyResponse(!publicKey.isBlank() && !privateKey.isBlank(),
                publicKey.isBlank() ? null : publicKey);
    }

    @Transactional
    public void saveSubscription(AppUser user, PushSubscriptionRequest request) {
        validatePushEndpoint(request.endpoint());
        String endpointHash = PushSubscription.hashEndpoint(request.endpoint());
        PushSubscription subscription = subscriptions.findByEndpointHash(endpointHash)
                .orElseGet(() -> new PushSubscription(user, request.endpoint(), request.keys().p256dh(), request.keys().auth()));
        subscription.update(user, request.keys().p256dh(), request.keys().auth());
        subscriptions.save(subscription);
    }

    private void validatePushEndpoint(String endpoint) {
        try {
            URI uri = URI.create(endpoint);
            String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase();
            boolean trustedHost = host.equals("fcm.googleapis.com")
                    || host.equals("web.push.apple.com")
                    || host.endsWith(".push.services.mozilla.com")
                    || host.endsWith(".notify.windows.com");
            if (!"https".equalsIgnoreCase(uri.getScheme()) || !trustedHost || uri.getUserInfo() != null) {
                throw new IllegalArgumentException("Unsupported Web Push endpoint.");
            }
        } catch (IllegalArgumentException ex) {
            throw new IllegalArgumentException("Invalid Web Push endpoint.");
        }
    }

    @Transactional
    public void removeSubscription(AppUser user, String endpoint) {
        subscriptions.deleteByEndpointHashAndUser_Id(PushSubscription.hashEndpoint(endpoint), user.getId());
    }

    @Transactional
    public void notifyRecipient(MessageResponse message) {
        try {
            if (publicKey.isBlank() || privateKey.isBlank()) {
                log.warn("Web Push is disabled because VAPID keys are not configured.");
                return;
            }
            var conversation = conversations.findById(message.conversationId()).orElse(null);
            if (conversation == null) {
                log.warn("Skipping push for missing conversation {}", message.conversationId());
                return;
            }
            List<AppUser> recipients = conversation.getParticipants().stream()
                    .filter(member -> !member.getId().equals(message.sender().id())).toList();
            List<PushSubscription> targets = recipients.stream()
                    .flatMap(recipient -> subscriptions.findAllByUser_Id(recipient.getId()).stream()).toList();
            if (targets.isEmpty()) {
                log.info("No Web Push subscriptions for conversation {}", message.conversationId());
                return;
            }
            String body = message.content() == null || message.content().isBlank()
                    ? "Sent an attachment" : message.content().replaceAll("\\s+", " ").trim();
            if (body.length() > 180) body = body.substring(0, 177) + "…";
            for (PushSubscription target : targets) {
                try {
                    String payload = "{\"title\":" + json("Message from " + message.sender().displayName())
                            + ",\"body\":" + json(body) + ",\"conversationId\":" + message.conversationId() + "}";
                    Notification notification = new Notification(target.getEndpoint(),
                            target.getPublicKey(), target.getAuthSecret(), payload.getBytes(StandardCharsets.UTF_8));
                    HttpResponse response = sendWithRetry(notification);
                    int status = response.getStatusLine().getStatusCode();
                    if (status == 404 || status == 410) subscriptions.delete(target);
                    else if (status >= 400) log.warn("Web Push provider rejected a notification with status {}", status);
                    else log.debug("Web Push accepted notification for conversation {} with status {}", message.conversationId(), status);
                } catch (Exception ex) {
                    log.warn("Could not deliver push in conversation {} ({})", message.conversationId(), ex.getClass().getSimpleName());
                }
            }
        } catch (RuntimeException ex) {
            log.error("Could not prepare Web Push for conversation {} ({})",
                    message.conversationId(), ex.getClass().getSimpleName());
        }
    }

    private HttpResponse sendWithRetry(Notification notification) throws Exception {
        var webPush = new nl.martijndwars.webpush.PushService(publicKey, privateKey, subject);
        for (int attempt = 0; attempt < 3; attempt++) {
            try {
                HttpResponse response = webPush.send(notification);
                int status = response.getStatusLine().getStatusCode();
                if ((status == 429 || status >= 500) && attempt < 2) {
                    Thread.sleep((attempt + 1) * 250L);
                    continue;
                }
                return response;
            } catch (Exception exception) {
                if (attempt == 2) throw exception;
                try {
                    Thread.sleep((attempt + 1) * 250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw interrupted;
                }
            }
        }
        throw new IllegalStateException("Push delivery exhausted its retry attempts.");
    }

    private String json(String value) {
        StringBuilder result = new StringBuilder(value.length() + 2).append('"');
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '"' -> result.append("\\\"");
                case '\\' -> result.append("\\\\");
                case '\b' -> result.append("\\b");
                case '\f' -> result.append("\\f");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> {
                    if (character < 0x20) result.append(String.format("\\u%04x", (int) character));
                    else result.append(character);
                }
            }
        }
        return result.append('"').toString();
    }

}
