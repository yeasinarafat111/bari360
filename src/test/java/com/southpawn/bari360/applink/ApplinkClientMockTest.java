package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.southpawn.bari360.config.AppProperties;
import java.net.Socket;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

/** Runs against the local Applink mock (node scripts/mock-applink.mjs, port 8089); skipped if it is not running. */
class ApplinkClientMockTest {

    static final String BASE = "http://127.0.0.1:8089";

    @BeforeAll
    static void mockUp() {
        try (var s = new Socket("127.0.0.1", 8089)) {
        } catch (Exception e) {
            assumeTrue(false, "mock not running");
        }
    }

    private static ApplinkClient client(String base) {
        return new ApplinkClientImpl(new AppProperties("APP_019319", "mock-password", base));
    }

    @Test
    void happyPaths() {
        var c = client(BASE);
        assertEquals("S1000", c.sendSms("8801712345678", "hi"));
        String ref = c.requestOtp("8801712345678");
        assertNotNull(ref);
        assertTrue(c.verifyOtp(ref, "123456"));
        assertEquals("REGISTERED", c.getSubscriberChargingInfo("8801712345678"));
    }

    @Test
    void failureBodiesAreNotSuccess() {
        var c = client(BASE + "/fail");
        assertNotEquals("S1000", c.sendSms("8801712345678", "hi"));
        assertNull(c.requestOtp("8801712345678"));
        assertFalse(c.verifyOtp("1", "1"));
        assertNull(c.getSubscriberChargingInfo("8801712345678"));
    }
}
