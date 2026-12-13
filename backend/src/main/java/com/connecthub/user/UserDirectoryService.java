package com.connecthub.user;

import com.connecthub.presence.PresenceService;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class UserDirectoryService {

    private static final int RESULT_LIMIT = 20;

    private final AppUserRepository users;
    private final PresenceService presence;

    public UserDirectoryService(AppUserRepository users, PresenceService presence) {
        this.users = users;
        this.presence = presence;
    }

    @Transactional(readOnly = true)
    public List<UserSummary> search(AppUser currentUser, String query) {
        if (query == null || query.trim().length() < 2) {
            return List.of();
        }
        String normalizedQuery = query.trim();
        if (normalizedQuery.length() > 100) {
            throw new IllegalArgumentException("Search query must be 100 characters or fewer.");
        }

        return users.searchDirectory(
                        currentUser.getId(),
                        normalizedQuery,
                        PageRequest.of(0, RESULT_LIMIT, Sort.by(Sort.Direction.ASC, "displayName")))
                .map(user -> UserSummary.from(user, presence.isOnline(user.getEmail())))
                .getContent();
    }

    @Transactional
    public UserSummary updateProfile(AppUser currentUser, UpdateProfileRequest request) {
        String displayName = request.displayName().trim();
        if (displayName.isEmpty()) throw new IllegalArgumentException("Display name is required.");
        currentUser.updateProfile(displayName, request.bio() == null ? "" : request.bio().trim());
        return UserSummary.from(currentUser, presence.isOnline(currentUser.getEmail()));
    }
}
