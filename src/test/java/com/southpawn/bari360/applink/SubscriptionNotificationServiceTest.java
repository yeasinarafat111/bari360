package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SubscriptionNotificationServiceTest {

    static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    SubscriptionRepository subs = mock(SubscriptionRepository.class);
    UserRepository users = mock(UserRepository.class);
    SubscriptionNotificationService service =
            new SubscriptionNotificationService(subs, users, Clock.fixed(NOW, ZoneOffset.UTC),
                    new com.southpawn.bari360.config.AlertsProperties(null, null));

    static final String MASKED = "tel:Zm9vYmFy+/=:banglalink";

    static SubscriptionNotification note(String status, String stamp) {
        return new SubscriptionNotification("APP", "pw", MASKED, status, stamp, "daily");
    }

    @BeforeEach
    void landlordExists() {
        var u = mock(User.class);
        when(u.getId()).thenReturn(7L);
        when(u.getSubscriberId()).thenReturn(MASKED);
        when(users.findBySubscriberId(MASKED)).thenReturn(Optional.of(u));
        when(subs.findById(7L)).thenReturn(Optional.empty());
    }

    @Test
    void createsRowKeyedByLandlordWithTheOpaqueSubscriberIdAndStatus() {
        assertTrue(service.apply(note("REGISTERED", "20261215160000")));
        var saved = ArgumentCaptor.forClass(Subscription.class);
        verify(subs).save(saved.capture());
        var s = saved.getValue();
        assertEquals(7L, s.getLandlordId());
        assertEquals(MASKED, s.getSubscriberId());
        assertEquals("REGISTERED", s.getStatus());
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), s.getLastChargedAt()); // 16:00 Dhaka = 10:00Z
        assertEquals(NOW, s.getLastConfirmedAt());
    }

    @Test
    void nonRegisteredStatusLeavesLastChargedAlone() {
        var existing = new Subscription();
        existing.setLandlordId(7L);
        existing.setLastChargedAt(Instant.parse("2026-12-01T00:00:00Z"));
        when(subs.findById(7L)).thenReturn(Optional.of(existing));

        assertTrue(service.apply(note("TEMPORARY_BLOCKED", "20261215160000")));
        assertEquals("TEMPORARY_BLOCKED", existing.getStatus());
        assertEquals(Instant.parse("2026-12-01T00:00:00Z"), existing.getLastChargedAt());
    }

    @Test
    void staleNotificationIsIgnored() {
        var existing = new Subscription();
        existing.setLandlordId(7L);
        existing.setStatus("REGISTERED");
        existing.setStatusUpdatedAt(Instant.parse("2026-12-15T12:00:00Z"));
        when(subs.findById(7L)).thenReturn(Optional.of(existing));

        assertFalse(service.apply(note("UNREGISTERED", "20261215160000"))); // 10:00Z is older than 12:00Z
        assertEquals("REGISTERED", existing.getStatus());
        verify(subs, never()).save(any(Subscription.class));
    }

    @Test
    void unknownSubscriberAndEmptyBodiesAreIgnored() {
        when(users.findByPhone("8801999999999")).thenReturn(Optional.empty());
        assertFalse(service.apply(new SubscriptionNotification("APP", "pw", "tel:8801999999999", "REGISTERED", null, null)));
        assertFalse(service.apply(new SubscriptionNotification("APP", "pw", null, "REGISTERED", null, null)));
        assertFalse(service.apply(note(" ", null)));
        assertFalse(service.apply(null));
        verify(subs, never()).save(any(Subscription.class));
    }

    @Test
    void parsesBothTimestampFormatsAndFallsBackToNow() {
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), service.parse("20261215160000"));
        assertEquals(Instant.parse("2026-12-15T10:00:00Z"), service.parse("2612151600"));
        assertEquals(NOW, service.parse("garbage"));
        assertEquals(NOW, service.parse(null));
    }

    @Test
    void toStringNeverContainsThePassword() {
        assertFalse(new SubscriptionNotification("APP", "topsecret", "tel:1", "REGISTERED", null, null).toString().contains("topsecret"));
    }
}
