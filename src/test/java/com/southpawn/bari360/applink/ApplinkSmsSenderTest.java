package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import org.junit.jupiter.api.Test;

class ApplinkSmsSenderTest {

    static final String PHONE = "8801712345678";

    ApplinkClient client = mock(ApplinkClient.class);
    SmsOptOutRegistry optOuts = mock(SmsOptOutRegistry.class);
    ApplinkSmsSender sender = new ApplinkSmsSender(client, optOuts);

    @Test
    void trueOnlyWhenStatusCodeIsS1000() {
        when(client.sendSms(PHONE, "hi")).thenReturn("S1000");
        assertTrue(sender.send(PHONE, "hi"));
    }

    @Test
    void anyOtherStatusIsFalse() {
        when(client.sendSms(PHONE, "hi")).thenReturn("E1313");
        assertFalse(sender.send(PHONE, "hi"));
        when(client.sendSms(PHONE, "hi")).thenReturn(ApplinkCodes.CLIENT_ERROR);
        assertFalse(sender.send(PHONE, "hi"));
    }

    @Test
    void aNotificationToAnOptedOutNumberIsNeverSent() {
        when(optOuts.isOptedOut(PHONE)).thenReturn(true);
        assertFalse(sender.send(PHONE, "Rent reminder"));
        assertFalse(sender.send(PHONE, "Rent reminder", SmsKind.NOTIFICATION));
        verifyNoInteractions(client);
    }

    @Test
    void signInCodesAndRepliesStillGoToAnOptedOutNumber() {
        when(optOuts.isOptedOut(PHONE)).thenReturn(true);
        when(client.sendSms(anyString(), anyString())).thenReturn("S1000");
        assertTrue(sender.send(PHONE, "code 123456", SmsKind.SIGN_IN));
        assertTrue(sender.send(PHONE, "texts are off", SmsKind.REPLY));
        verify(client, times(2)).sendSms(eq(PHONE), anyString());
    }

    @Test
    void numbersThatDidNotOptOutGetNotifications() {
        when(optOuts.isOptedOut(PHONE)).thenReturn(false);
        when(client.sendSms(PHONE, "hi")).thenReturn("S1000");
        assertTrue(sender.send(PHONE, "hi"));
    }
}
