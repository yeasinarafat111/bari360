package com.southpawn.bari360.applink;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/**
 * Dedupe store in the callback_events table with a 7-day TTL. Deliberately not @Transactional: each repository
 * call is its own transaction, so losing a race on the unique key is a clean "duplicate", not a rollback.
 */
@Service
public class JpaCallbackDedupe implements CallbackDedupe {

    static final Duration TTL = Duration.ofDays(7);
    private static final Logger log = LoggerFactory.getLogger(JpaCallbackDedupe.class);

    private final CallbackEventRepository events;
    private final Clock clock;

    public JpaCallbackDedupe(CallbackEventRepository events, Clock clock) {
        this.events = events;
        this.clock = clock;
    }

    @Override
    public boolean firstTime(String type, String key) {
        var now = clock.instant();
        String full = type + ":" + key;
        var existing = events.findByDedupeKey(full);
        if (existing.isPresent()) {
            var e = existing.get();
            if (e.getReceivedAt().isAfter(now.minus(TTL))) return false; // still inside the window
            e.setReceivedAt(now); // expired but not purged yet: treat as new
            events.save(e);
            return true;
        }
        try {
            events.saveAndFlush(new CallbackEvent(type, full, now));
            return true;
        } catch (DataIntegrityViolationException raced) {
            return false; // another delivery of the same callback won the insert
        }
    }

    @Scheduled(cron = "0 30 3 * * *", zone = "Asia/Dhaka")
    public void purgeExpired() {
        int n = events.deleteOlderThan(clock.instant().minus(TTL));
        log.info("callback dedupe purge removed={}", n);
    }
}
