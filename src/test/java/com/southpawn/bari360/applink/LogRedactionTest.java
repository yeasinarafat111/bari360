package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import org.junit.jupiter.api.Test;

class LogRedactionTest {
    @Test
    void numbersAreMaskedToTheLastThreeDigits() {
        assertEquals("***678", LogRedaction.msisdn("tel:8801712345678"));
        assertEquals("unknown", LogRedaction.msisdn(null));
    }

    @Test
    void plainKeepsOnlySafeCharactersAndCapsLength() {
        assertEquals("abc1", LogRedaction.plain("abc\n<1>"));
        assertEquals(40, LogRedaction.plain("a".repeat(100)).length());
    }

    @Test
    void thePasswordNeverReachesToString() {
        var n = new SubscriptionNotification("APP", "s3cret", "tel:8801712345678", "REGISTERED", "20261215160000", "daily");
        assertEquals(false, n.toString().contains("s3cret"));
    }
}
