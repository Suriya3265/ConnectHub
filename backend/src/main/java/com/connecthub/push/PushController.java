package com.connecthub.push;

import com.connecthub.user.CurrentUserService;
import jakarta.validation.Valid;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/push")
public class PushController {
    private final PushService push;
    private final CurrentUserService currentUsers;

    public PushController(PushService push, CurrentUserService currentUsers) {
        this.push = push;
        this.currentUsers = currentUsers;
    }

    @GetMapping("/public-key")
    public PushPublicKeyResponse publicKey() {
        return push.publicKey();
    }

    @PostMapping("/subscriptions")
    public void subscribe(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody PushSubscriptionRequest request) {
        push.saveSubscription(currentUsers.requireUser(jwt), request);
    }

    @DeleteMapping("/subscriptions")
    public void unsubscribe(@AuthenticationPrincipal Jwt jwt, @RequestParam String endpoint) {
        push.removeSubscription(currentUsers.requireUser(jwt), endpoint);
    }
}
