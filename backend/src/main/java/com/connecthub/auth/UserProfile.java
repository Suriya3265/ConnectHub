package com.connecthub.auth;

import com.connecthub.user.AppUser;

import java.time.Instant;

public record UserProfile(Long id, String displayName, String email, String bio, Instant createdAt) {

    public static UserProfile from(AppUser user) {
        return new UserProfile(user.getId(), user.getDisplayName(), user.getEmail(), user.getBio(), user.getCreatedAt());
    }
}
