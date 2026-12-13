package com.connecthub.auth;

public record AuthResponse(String accessToken, String tokenType, long expiresIn, UserProfile user) {}
