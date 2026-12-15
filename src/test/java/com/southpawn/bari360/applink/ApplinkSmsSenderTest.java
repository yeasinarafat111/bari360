package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

class ApplinkSmsSenderTest {

    ApplinkClient client = mock(ApplinkClient.class);
    ApplinkSmsSender sender = new ApplinkSmsSender(client);

    @Test
    void trueOnlyWhenStatusCodeIsS1000() {
        when(client.sendSms("8801712345678", "hi")).thenReturn("S1000");
        assertTrue(sender.send("8801712345678", "hi"));
    }

    @Test
    void anyOtherStatusIsFalse() {
        when(client.sendSms("8801712345678", "hi")).thenReturn("E1313");
        assertFalse(sender.send("8801712345678", "hi"));
        when(client.sendSms("8801712345678", "hi")).thenReturn(ApplinkCodes.CLIENT_ERROR);
        assertFalse(sender.send("8801712345678", "hi"));
    }
}
