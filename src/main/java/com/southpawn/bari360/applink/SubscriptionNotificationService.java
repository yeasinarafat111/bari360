package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import com.southpawn.bari360.auth.UserRepository;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Keeps the local subscriptions mirror in step with Applink's subscriber notifications. */
@Service
public class SubscriptionNotificationService {

    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private static final DateTimeFormatter LONG_STAMP = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final DateTimeFormatter SHORT_STAMP = DateTimeFormatter.ofPattern("yyMMddHHmm");

    private final SubscriptionRepository subscriptions;
    private final UserRepository users;
    private final PlanAccessService access;
    private final Clock clock;

    public SubscriptionNotificationService(SubscriptionRepository subscriptions, UserRepository users,
                                           PlanAccessService access, Clock clock) {
        this.subscriptions = subscriptions;
        this.users = users;
        this.access = access;
        this.clock = clock;
    }

    /** Upserts the landlord's row. Returns false when the notification was ignored (unknown user, stale, empty). */
    @Transactional
    public boolean apply(SubscriptionNotification n) {
        if (n == null || n.subscriberId() == null || n.status() == null || n.status().isBlank()) return false;
        String phone = n.subscriberId().startsWith("tel:") ? n.subscriberId().substring(4) : n.subscriberId();
        var user = users.findByPhone(phone);
        if (user.isEmpty()) return false;

        Instant at = parse(n.timeStamp());
        var sub = subscriptions.findById(user.get().getId()).orElseGet(() -> {
            var s = new Subscription();
            s.setLandlordId(user.get().getId());
            return s;
        });
        if (sub.getStatusUpdatedAt() != null && at.isBefore(sub.getStatusUpdatedAt())) return false; // older than what we hold

        sub.setSubscriberId(phone);
        sub.setStatus(n.status());
        sub.setStatusUpdatedAt(at);
        if ("REGISTERED".equals(n.status())) sub.setLastChargedAt(at);
        subscriptions.save(sub);
        access.invalidate(phone);
        return true;
    }

    /** Applink sends yyyyMMddHHmmss (sample) or yyMMddHHmm (docs); parse on length, Dhaka time. */
    Instant parse(String stamp) {
        try {
            if (stamp != null && stamp.length() == 14) return LocalDateTime.parse(stamp, LONG_STAMP).atZone(DHAKA).toInstant();
            if (stamp != null && stamp.length() == 10) return LocalDateTime.parse(stamp, SHORT_STAMP).atZone(DHAKA).toInstant();
        } catch (DateTimeParseException ignored) {
            // fall through to now
        }
        return clock.instant();
    }
}
