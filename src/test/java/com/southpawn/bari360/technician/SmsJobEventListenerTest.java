package com.southpawn.bari360.technician;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SmsSender;
import org.junit.jupiter.api.Test;

class SmsJobEventListenerTest {

    SmsSender sms = mock(SmsSender.class);
    SmsJobEventListener listener = new SmsJobEventListener(sms);

    JobEvent event(JobStatus status) {
        return new JobEvent(3L, "8801711111111", "8801733333333", "Karim", "Plumber", status);
    }

    @Test
    void bookingTextsTechnicianAndRequester() {
        when(sms.send(anyString(), anyString())).thenReturn(true);
        listener.onBooked(event(JobStatus.REQUESTED));
        verify(sms).send("8801733333333", "New Plumber job request on Bari360. Open the app to accept it.");
        verify(sms).send("8801711111111", "Your Plumber request was sent to Karim. We will text you when it changes.");
        verifyNoMoreInteractions(sms);
    }

    @Test
    void statusChangeTextsOnlyTheRequester() {
        listener.onStatusChanged(event(JobStatus.ACCEPTED));
        verify(sms).send("8801711111111", "Your Plumber job with Karim is now accepted.");
        verifyNoMoreInteractions(sms);
    }

    @Test
    void aFailingSmsNeverEscapesAndTheOtherTextStillGoes() {
        when(sms.send("8801733333333", "New Plumber job request on Bari360. Open the app to accept it."))
                .thenThrow(new IllegalStateException("boom"));
        listener.onBooked(event(JobStatus.REQUESTED));
        verify(sms, times(2)).send(anyString(), anyString());
    }
}
