package com.southpawn.bari360.tenancy;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SmsSender;
import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class SmsTenancyEventListenerTest {

    SmsSender sms = mock(SmsSender.class);
    SmsTenancyEventListener listener = new SmsTenancyEventListener(sms);
    TenancyEvent event = new TenancyEvent(7L, "8801711111111", "8801722222222", "Rahman Villa", "A1",
            new BigDecimal("12000.00"));

    @Test
    void requestTextsTheLandlord() {
        when(sms.send(anyString(), anyString())).thenReturn(true);
        listener.onRequested(event);
        verify(sms).send("8801722222222", "New tenant request for flat A1 at Rahman Villa. Open Bari360 to review.");
        verifyNoMoreInteractions(sms);
    }

    @Test
    void approvalTextsTheTenantWithTheRent() {
        listener.onApproved(event);
        verify(sms).send("8801711111111", "You are approved for flat A1 at Rahman Villa. Rent BDT 12,000/month.");
        verifyNoMoreInteractions(sms);
    }

    @Test
    void rejectionTextsTheTenant() {
        listener.onRejected(event);
        verify(sms).send("8801711111111", "Your request for flat A1 was not approved.");
        verifyNoMoreInteractions(sms);
    }

    @Test
    void aFailingSmsNeverEscapes() {
        when(sms.send(anyString(), anyString())).thenReturn(false).thenThrow(new IllegalStateException("boom"));
        listener.onRequested(event);
        listener.onApproved(event);
    }

    @Test
    void aMissingPhoneIsSkipped() {
        listener.onApproved(new TenancyEvent(7L, null, "8801722222222", "B", "A1", BigDecimal.TEN));
        verifyNoInteractions(sms);
    }
}
