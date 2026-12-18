package com.southpawn.bari360.sms;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import org.junit.jupiter.api.Test;

class SmsPreferenceServiceTest {

    static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
    static final String PHONE = "8801712345678";

    SmsOptOutRepository repo = mock(SmsOptOutRepository.class);
    SmsPreferenceService service = new SmsPreferenceService(repo, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void optOutStoresThePhoneOnce() {
        when(repo.existsById(PHONE)).thenReturn(false);
        service.optOut(PHONE);
        verify(repo).save(argThat(o -> PHONE.equals(o.getPhone()) && NOW.equals(o.getOptedOutAt())));

        when(repo.existsById(PHONE)).thenReturn(true);
        service.optOut(PHONE); // repeating "stop" changes nothing
        verify(repo, times(1)).save(any());
    }

    @Test
    void optInRemovesIt() {
        service.optIn(PHONE);
        verify(repo).deleteById(PHONE);
    }

    @Test
    void isOptedOutAsksTheTable() {
        when(repo.existsById(PHONE)).thenReturn(true);
        assertTrue(service.isOptedOut(PHONE));
        assertFalse(service.isOptedOut(null));
    }
}
