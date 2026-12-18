package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;

class SubscriptionReconcilerTest {

    static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
    static final String PHONE = "8801712345678";

    SubscriptionRepository repo = mock(SubscriptionRepository.class);
    ApplinkClient applink = mock(ApplinkClient.class);
    SubscriptionReconciler job = new SubscriptionReconciler(repo, applink, Clock.fixed(NOW, ZoneOffset.UTC));

    private Subscription row(String status) {
        var s = new Subscription();
        s.setLandlordId(1L);
        s.setSubscriberId(PHONE);
        s.setStatus(status);
        when(repo.findByStatusIn(SubscriptionReconciler.WATCHED)).thenReturn(List.of(s));
        return s;
    }

    @Test
    void sameStatusJustStampsLastConfirmedAt() {
        var s = row("REGISTERED");
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("REGISTERED");
        assertEquals(1, job.reconcile());
        assertEquals(NOW, s.getLastConfirmedAt());
        assertNull(s.getStatusUpdatedAt());
    }

    @Test
    void changedStatusIsCorrectedInTheMirror() {
        var s = row("REGISTERED");
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn("UNREGISTERED");
        job.reconcile();
        assertEquals("UNREGISTERED", s.getStatus());
        assertEquals(NOW, s.getStatusUpdatedAt());
        verify(repo).save(s);
    }

    @Test
    void unreachableApplinkLeavesTheRowUntouched() {
        var s = row("REGISTERED");
        when(applink.getSubscriberChargingInfo(PHONE)).thenReturn(null);
        assertEquals(0, job.reconcile());
        assertNull(s.getLastConfirmedAt());
        assertEquals("REGISTERED", s.getStatus());
        verify(repo, never()).save(any());
    }

    @Test
    void isScheduledEverySixHours() throws Exception {
        var m = SubscriptionReconciler.class.getMethod("scheduled");
        var a = m.getAnnotation(org.springframework.scheduling.annotation.Scheduled.class);
        assertEquals("PT6H", a.fixedRateString());
    }
}
