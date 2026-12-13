package com.connecthub.push;

import java.util.Base64;

final class VapidKeyFormat {
    private VapidKeyFormat() {}

    static String toUrlSafe(String encodedKey) {
        if (encodedKey == null || encodedKey.isBlank()) return encodedKey;
        String standard = encodedKey.replace('-', '+').replace('_', '/');
        return Base64.getUrlEncoder().withoutPadding()
                .encodeToString(Base64.getDecoder().decode(standard));
    }
}
