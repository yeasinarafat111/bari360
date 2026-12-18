package com.southpawn.bari360.technician;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.notify.Notifier;
import java.math.BigDecimal;
import com.southpawn.bari360.applink.MessageTemplates;
import org.junit.jupiter.api.Test;

class SmsJobEventListenerTest {

    Notifier sms = mock(Notifier.class);
    SmsJobEventListener listener = new SmsJobEventListener(sms);

    JobEvent event(JobStatus status) {
        return JobEvent.simple(3L, "8801711111111", "8801733333333", "Karim", "Plumber", status);
    }

    @Test
    void bookingTextsTechnicianAndRequester() {
        when(sms.notify(anyString(), anyString())).thenReturn(true);
        listener.onBooked(event(JobStatus.REQUESTED));
        verify(sms).notify("8801733333333", MessageTemplates.jobBookedTechnician("Plumber"));
        verify(sms).notify("8801711111111", MessageTemplates.jobBookedRequester("Karim", "Plumber"));
        verifyNoMoreInteractions(sms);
    }

    @Test
    void acceptedSends4DigitStartCodeToCustomer() {
        JobEvent e = new JobEvent(7L, "8801711111111", "Tenant", "8801733333333", "Salma",
                null, "AC", JobStatus.ACCEPTED, BigDecimal.valueOf(800), "4321", null, false, false);
        listener.onAccepted(e);
        verify(sms).notify(eq("8801711111111"), contains("4321"));
        verify(sms).notify(eq("8801733333333"), contains("accepted"));
    }

    @Test
    void startedSends4DigitFinishCodeToCustomer() {
        JobEvent e = new JobEvent(7L, "8801711111111", "Tenant", "8801733333333", "Salma",
                null, "AC", JobStatus.STARTED, BigDecimal.valueOf(800), "9876", null, false, false);
        listener.onStarted(e);
        verify(sms).notify(eq("8801711111111"), contains("9876"));
    }

    @Test
    void closedSendsSmsRatePrompt() {
        listener.onClosed(event(JobStatus.CLOSED));
        verify(sms).notify(eq("8801711111111"), contains("bari360 rate 3 5"));
    }

    @Test
    void extraWorkAcRefillSendsTipToLandlordAndDecisionBothWays() {
        JobEvent req = new JobEvent(9L, "8801711111111", "Tenant", "8801733333333", "Salma",
                "8801799999999", "AC", JobStatus.STARTED, BigDecimal.valueOf(2500), null,
                "AC gas refill", true, false);
        listener.onExtraWorkRequested(req);
        verify(sms).notify(eq("8801799999999"), contains("Ask for gauge reading."));

        JobEvent decided = new JobEvent(9L, "8801711111111", "Tenant", "8801733333333", "Salma",
                "8801799999999", "AC", JobStatus.STARTED, BigDecimal.valueOf(2500), null,
                "AC gas refill", true, true);
        listener.onExtraWorkDecided(decided);
        verify(sms).notify(eq("8801733333333"), contains("approved"));
        verify(sms).notify(eq("8801711111111"), contains("approved"));
        verify(sms).notify(eq("8801799999999"), contains("approved"));
    }

    @Test
    void aFailingSmsNeverEscapesAndTheOtherTextStillGoes() {
        when(sms.notify("8801733333333", MessageTemplates.jobBookedTechnician("Plumber")))
                .thenReturn(false);
        listener.onBooked(event(JobStatus.REQUESTED));
        verify(sms, times(2)).notify(anyString(), anyString());
    }
}
