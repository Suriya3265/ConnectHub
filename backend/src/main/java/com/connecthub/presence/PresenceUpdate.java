package com.connecthub.presence;

import com.connecthub.user.UserSummary;

import java.time.Instant;

public record PresenceUpdate(UserSummary user, boolean online, Instant changedAt) {}
