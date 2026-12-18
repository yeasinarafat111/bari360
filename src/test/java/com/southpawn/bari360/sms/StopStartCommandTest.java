package com.southpawn.bari360.sms;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.User;
import java.util.List;
import org.junit.jupiter.api.Test;

class StopStartCommandTest {

    SmsPreferenceService prefs = mock(SmsPreferenceService.class);

    static User user(String phone) {
        var u = new User();
        u.setPhone(phone);
        u.setSubscriberId(phone);
        return u;
    }

    @Test
    void stopOptsOutAndConfirms() {
        var stop = new StopCommand(prefs);
        assertEquals(MessageTemplates.optedOut(), stop.reply(user("8801712345678")));
        verify(prefs).optOut("8801712345678");
        assertEquals(List.of("stop", "off"), stop.names());
        assertTrue(stop.openToUnknown());
    }

    @Test
    void startOptsBackIn() {
        var start = new StartCommand(prefs);
        assertEquals(MessageTemplates.optedIn(), start.reply(user("8801712345678")));
        verify(prefs).optIn("8801712345678");
        assertTrue(start.openToUnknown());
    }
}
