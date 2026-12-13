package com.connecthub.push;

import com.connecthub.user.AppUser;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

@Entity
@Table(name = "web_push_subscriptions", uniqueConstraints =
        @UniqueConstraint(name = "uk_web_push_endpoint_hash", columnNames = "endpoint_hash"))
public class PushSubscription {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private AppUser user;

    @Column(nullable = false, length = 2048)
    private String endpoint;

    @Column(name = "endpoint_hash", nullable = false, length = 64)
    private String endpointHash;

    @Column(name = "public_key", nullable = false, length = 256)
    private String publicKey;

    @Column(name = "auth_secret", nullable = false, length = 128)
    private String authSecret;

    protected PushSubscription() {}

    public PushSubscription(AppUser user, String endpoint, String publicKey, String authSecret) {
        this.user = user;
        this.endpoint = endpoint;
        this.endpointHash = hashEndpoint(endpoint);
        this.publicKey = publicKey;
        this.authSecret = authSecret;
    }

    public void update(AppUser user, String publicKey, String authSecret) {
        this.user = user;
        this.publicKey = publicKey;
        this.authSecret = authSecret;
    }

    public Long getId() { return id; }
    public AppUser getUser() { return user; }
    public String getEndpoint() { return endpoint; }
    public String getEndpointHash() { return endpointHash; }
    public String getPublicKey() { return publicKey; }
    public String getAuthSecret() { return authSecret; }

    public static String hashEndpoint(String endpoint) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(endpoint.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is unavailable.", ex);
        }
    }
}
