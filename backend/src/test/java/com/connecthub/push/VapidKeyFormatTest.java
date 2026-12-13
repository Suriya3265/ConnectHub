package com.connecthub.push;

import org.junit.jupiter.api.Test;

import java.util.Base64;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class VapidKeyFormatTest {
    @Test
    void convertsStandardBase64ToUnpaddedBase64Url() {
        String standard = Base64.getEncoder().encodeToString(new byte[]{(byte) 0xfb, (byte) 0xff});

        assertEquals("-_8", VapidKeyFormat.toUrlSafe(standard));
    }

    @Test
    void acceptsAlreadyUrlSafeKeys() {
        assertEquals("-_8", VapidKeyFormat.toUrlSafe("-_8"));
    }

    @Test
    void keepsAnUnsetKeyUnset() {
        assertNull(VapidKeyFormat.toUrlSafe(null));
        assertEquals("", VapidKeyFormat.toUrlSafe(""));
    }
}
