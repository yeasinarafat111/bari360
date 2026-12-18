package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;

class JpaCallbackDedupeTest {

    static final Instant NOW = Instant.parse("2026-12-18T10:00:00Z");
    CallbackEventRepository repo = mock(CallbackEventRepository.class);
    JpaCallbackDedupe dedupe = new JpaCallbackDedupe(repo, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void unseenKeyIsFirstAndIsStored() {
        when(repo.findByDedupeKey("t:k")).thenReturn(Optional.empty());
        assertTrue(dedupe.firstTime("t", "k"));
        verify(repo).saveAndFlush(any(CallbackEvent.class));
    }

    @Test
    void keyInsideTheTtlIsADuplicate() {
        when(repo.findByDedupeKey("t:k")).thenReturn(Optional.of(new CallbackEvent("t", "t:k", NOW.minus(JpaCallbackDedupe.TTL).plusSeconds(60))));
        assertFalse(dedupe.firstTime("t", "k"));
        verify(repo, never()).saveAndFlush(any());
    }

    @Test
    void keyOlderThanTheTtlCountsAsNewAndIsRefreshed() {
        var old = new CallbackEvent("t", "t:k", NOW.minus(JpaCallbackDedupe.TTL).minusSeconds(60));
        when(repo.findByDedupeKey("t:k")).thenReturn(Optional.of(old));
        assertTrue(dedupe.firstTime("t", "k"));
        assertEquals(NOW, old.getReceivedAt());
    }

    @Test
    void losingTheInsertRaceIsADuplicate() {
        when(repo.findByDedupeKey("t:k")).thenReturn(Optional.empty());
        when(repo.saveAndFlush(any())).thenThrow(new DataIntegrityViolationException("dup"));
        assertFalse(dedupe.firstTime("t", "k"));
    }

    @Test
    void purgeDeletesEverythingOlderThanTheTtl() {
        dedupe.purgeExpired();
        verify(repo).deleteOlderThan(NOW.minus(JpaCallbackDedupe.TTL));
    }
}
