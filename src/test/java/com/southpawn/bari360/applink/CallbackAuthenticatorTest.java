package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;

import com.southpawn.bari360.config.AppProperties;
import org.junit.jupiter.api.Test;

class CallbackAuthenticatorTest {

    CallbackAuthenticator auth = new CallbackAuthenticator(new AppProperties("APP_1", "secret", "http://x"), new com.southpawn.bari360.config.AlertsProperties(null, null));

    @Test
    void notifyNeedsBothIdAndPassword() {
        assertTrue(auth.notifyAllowed("APP_1", "secret"));
        assertFalse(auth.notifyAllowed("APP_1", "wrong"));
        assertFalse(auth.notifyAllowed("APP_2", "secret"));
        assertFalse(auth.notifyAllowed(null, "secret"));
        assertFalse(auth.notifyAllowed("APP_1", null));
    }

    @Test
    void smsRejectsOnlyAWrongApplicationId() {
        assertTrue(auth.smsAllowed(null));
        assertTrue(auth.smsAllowed("APP_1"));
        assertFalse(auth.smsAllowed("APP_2"));
    }

    @Test
    void missingConfiguredSecretNeverMatches() {
        var open = new CallbackAuthenticator(new AppProperties("APP_1", null, "http://x"), new com.southpawn.bari360.config.AlertsProperties(null, null));
        assertFalse(open.notifyAllowed("APP_1", "anything"));
    }
}
