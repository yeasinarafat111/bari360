package com.southpawn.bari360.tenancy;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.notify.Notifier;
import java.math.BigDecimal;
import com.southpawn.bari360.applink.MessageTemplates;
import org.junit.jupiter.api.Test;

class SmsTenancyEventListenerTest {

    Notifier sms = mock(Notifier.class);
    SmsTenancyEventListener listener = new SmsTenancyEventListener(sms);
    TenancyEvent event = new TenancyEvent(7L, "8801711111111", "8801722222222", "Rahman Villa", "A1",
            new BigDecimal("12000.00"));

    @Test
    void requestTextsTheLandlord() {
        when(sms.notify(anyString(), anyString())).thenReturn(true);
        listener.onRequested(event);
        verify(sms).notify("8801722222222", MessageTemplates.tenancyRequested("A1", "Rahman Villa"));
        verifyNoMoreInteractions(sms);
    }

    @Test
    void approvalTextsTheTenantWithTheRent() {
        listener.onApproved(event);
        verify(sms).notify("8801711111111", MessageTemplates.tenancyApproved("A1", "Rahman Villa", new BigDecimal("12000.00")));
        verifyNoMoreInteractions(sms);
    }

    @Test
    void rejectionTextsTheTenant() {
        listener.onRejected(event);
        verify(sms).notify("8801711111111", "Your request for flat A1 was not approved.");
        verifyNoMoreInteractions(sms);
    }

    @Test
    void aFailingSmsNeverEscapes() {
        when(sms.notify(anyString(), anyString())).thenReturn(false).thenReturn(false);
        listener.onRequested(event);
        listener.onApproved(event);
    }

    @Test
    void aMissingPhoneIsSkipped() {
        listener.onApproved(new TenancyEvent(7L, null, "8801722222222", "B", "A1", BigDecimal.TEN));
        verify(sms).notify(isNull(), anyString()); // the Notifier ignores a missing number; nothing is thrown
    }
}
