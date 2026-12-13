package com.connecthub.user;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/users")
public class UserDirectoryController {

    private final CurrentUserService currentUsers;
    private final UserDirectoryService directory;

    public UserDirectoryController(CurrentUserService currentUsers, UserDirectoryService directory) {
        this.currentUsers = currentUsers;
        this.directory = directory;
    }

    @GetMapping("/search")
    public List<UserSummary> search(
            @AuthenticationPrincipal Jwt jwt,
            @RequestParam String query
    ) {
        return directory.search(currentUsers.requireUser(jwt), query);
    }

    @PutMapping("/me")
    public UserSummary updateProfile(@AuthenticationPrincipal Jwt jwt, @Valid @RequestBody UpdateProfileRequest request) {
        return directory.updateProfile(currentUsers.requireUser(jwt), request);
    }
}
