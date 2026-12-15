package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.PlanAccessService.Access;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class PlanAccessServiceTest {

    static final String PHONE = "8801712345678";

    /** A clock the test can move forward. */
    static class MovableClock extends Clock {
        Instant now = Instant.parse("2026-12-15T10:00:00Z");
        public ZoneId getZone() { return ZoneOffset.UTC; }
        public Clock withZone(ZoneId zone) { return this; }
        public Instant instant() { return now; }
    }

    ApplinkClient applink = mock(ApplinkClient.class);
    SubscriptionRepository repo = mock(SubscriptionRepository.class);
    MovableClock clock = new MovableClock();
    PlanAccessService service = new PlanAccessService(applink, repo, clock);

    @Test
    void registeredAndTrialAreAllowed() {
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("REGISTERED");
        assertEquals(Access.ALLOWED, service.accessFor(1L, PHONE));
        service.invalidate(PHONE);
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("TRIAL");
        assertEquals(Access.ALLOWED, service.accessFor(1L, PHONE));
    }

    @Test
    void temporaryBlockedIsBlocked() {
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("TEMPORARY_BLOCKED");
        assertEquals(Access.BLOCKED, service.accessFor(1L, PHONE));
    }

    @Test
    void everyOtherStatusNeedsAPlan() {
        for (String status : new String[]{"INITIAL", "REG_PENDING", "UNREGISTERED"}) {
            service.invalidate(PHONE);
            when(applink.getSubscriberChargingInfo(PHONE)).thenReturn(status);
            assertEquals(Access.NEEDS_PLAN, service.accessFor(1L, PHONE), status);
        }
    }

    @Test
    void answerIsCachedForTenMinutesThenRefreshed() {
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("REGISTERED");
        service.accessFor(1L, PHONE);
        clock.now = clock.now.plus(Duration.ofMinutes(9));
        service.accessFor(1L, PHONE);
        verify(applink, times(1)).getSubscriberChargingInfo(PHONE);

        clock.now = clock.now.plus(Duration.ofMinutes(2)); // 11 minutes after the first lookup
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("TEMPORARY_BLOCKED");
        assertEquals(Access.BLOCKED, service.accessFor(1L, PHONE));
        verify(applink, times(2)).getSubscriberChargingInfo(PHONE);
    }

    @Test
    void invalidateForcesANewLookup() {
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("REGISTERED");
        service.accessFor(1L, PHONE);
        service.invalidate(PHONE);
        service.accessFor(1L, PHONE);
        verify(applink, times(2)).getSubscriberChargingInfo(PHONE);
    }

    @Test
    void whenApplinkIsUnreachableTheLocalMirrorDecidesAndIsNotCached() {
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn(null);
        var s = new Subscription();
        s.setStatus("REGISTERED");
        when(repo.findById(1L)).thenReturn(Optional.of(s));
        assertEquals(Access.ALLOWED, service.accessFor(1L, PHONE));

        s.setStatus("TEMPORARY_BLOCKED");
        assertEquals(Access.BLOCKED, service.accessFor(1L, PHONE)); // not cached, asked again
        verify(applink, times(2)).getSubscriberChargingInfo(PHONE);
    }

    @Test
    void noAnswerAndNoMirrorNeedsAPlan() {
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn(null);
        when(repo.findById(1L)).thenReturn(Optional.empty());
        assertEquals(Access.NEEDS_PLAN, service.accessFor(1L, PHONE));
    }
}
