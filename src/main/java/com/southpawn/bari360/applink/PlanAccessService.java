package com.southpawn.bari360.applink;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

/**
 * May this landlord use landlord-only features? Asks Applink (getSubscriberChargingInfo) and caches the
 * answer for 10 minutes per phone. If Applink cannot be reached, falls back to the local mirror.
 */
@Service
public class PlanAccessService {

    static final Duration CACHE_TTL = Duration.ofMinutes(10);

    public enum Access { ALLOWED, BLOCKED, NEEDS_PLAN }

    private record Cached(String status, Instant at) {}

    private final Map<String, Cached> cache = new ConcurrentHashMap<>();
    private final ApplinkClient applink;
    private final SubscriptionRepository subscriptions;
    private final Clock clock;

    public PlanAccessService(ApplinkClient applink, SubscriptionRepository subscriptions, Clock clock) {
        this.applink = applink;
        this.subscriptions = subscriptions;
        this.clock = clock;
    }

    public Access accessFor(Long landlordId, String phone) {
        return toAccess(statusOf(landlordId, phone));
    }

    /** Forget the cached answer, e.g. after the plan was activated or a notification arrived. */
    public void invalidate(String phone) {
        cache.remove(phone);
    }

    private String statusOf(Long landlordId, String phone) {
        Instant now = clock.instant();
        Cached hit = cache.get(phone);
        if (hit != null && now.isBefore(hit.at().plus(CACHE_TTL))) return hit.status();

        String status = applink.getSubscriberChargingInfo(phone);
        if (status != null) {
            cache.put(phone, new Cached(status, now));
            return status;
        }
        return subscriptions.findById(landlordId).map(Subscription::getStatus).orElse(null); // Applink unreachable
    }

    private static Access toAccess(String status) {
        if (status == null) return Access.NEEDS_PLAN;
        if (Set.of("REGISTERED", "TRIAL").contains(status)) return Access.ALLOWED;
        if ("TEMPORARY_BLOCKED".equals(status)) return Access.BLOCKED;
        return Access.NEEDS_PLAN;
    }
}
