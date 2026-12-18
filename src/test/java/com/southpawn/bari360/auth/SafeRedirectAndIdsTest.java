package com.southpawn.bari360.auth;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import org.junit.jupiter.api.Test;

class SafeRedirectAndIdsTest {
    @Test
    void onlySameSiteRelativePathsAreFollowed() {
        assertEquals("/technicians/apply", SafeRedirect.path("/technicians/apply"));
        assertEquals("/jobs/5?x=1", SafeRedirect.path(" /jobs/5?x=1 "));
        for (String bad : new String[]{null, "", "technicians", "//evil.com", "/\\evil.com", "https://evil.com", "http://x",
                "javascript:alert(1)", "/ok\r\nSet-Cookie: a=b", "/a\\b", "/" + "a".repeat(250)}) {
            assertNull(SafeRedirect.path(bad), String.valueOf(bad));
        }
        assertEquals("/", SafeRedirect.pathOr("//evil.com", "/"));
    }

    @Test
    void subscriberIdsAreOpaqueAndLogsAreMasked() {
        String masked = "tel:Zm9vYmFy+/=:banglalink";
        assertTrue(SubscriberIds.valid(masked));
        assertTrue(SubscriberIds.valid("tel:8801712345678"));
        assertFalse(SubscriberIds.valid("<script>"));
        assertFalse(SubscriberIds.valid(null));
        assertEquals(List.of(masked, "Zm9vYmFy+/=:banglalink"), SubscriberIds.candidates(masked).subList(0, 2));
        assertTrue(SubscriberIds.candidates("8801712345678").contains("tel:8801712345678"));
        assertEquals("***678", SubscriberIds.mask("tel:8801712345678"));
        String m = SubscriberIds.mask(masked);
        assertTrue(m.startsWith("sub#"));
        assertFalse(m.contains("Zm9v"));
        assertEquals("unknown", SubscriberIds.mask(null));
    }
}
