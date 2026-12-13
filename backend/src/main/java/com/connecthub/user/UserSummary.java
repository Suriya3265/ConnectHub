package com.connecthub.user;

public record UserSummary(Long id, String displayName, String email, boolean online, String bio) {

    public static UserSummary from(AppUser user) {
        return from(user, false);
    }

    public static UserSummary from(AppUser user, boolean online) {
        return new UserSummary(user.getId(), user.getDisplayName(), user.getEmail(), online, user.getBio());
    }
}
