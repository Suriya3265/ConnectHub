package com.connecthub.websocket;

import java.security.Principal;

public record ConnectHubPrincipal(Long userId, String email) implements Principal {

    @Override
    public String getName() {
        return email;
    }
}
