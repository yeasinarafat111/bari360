package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.auth.SubscriberIds;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.config.AlertsProperties;
import java.util.Optional;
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
    private final Clock clock;

    private final String alertsAppId;

    public SubscriptionNotificationService(SubscriptionRepository subscriptions, UserRepository users, Clock clock,
                                           AlertsProperties alerts) {
        this.subscriptions = subscriptions;
        this.users = users;
        this.clock = clock;
        this.alertsAppId = alerts.enabled() ? alerts.appId() : null;
    }

    /** Upserts the landlord's row. Returns false when the notification was ignored (unknown user, stale, empty). */
    @Transactional
    public boolean apply(SubscriptionNotification n) {
        if (n == null || n.subscriberId() == null || n.status() == null || n.status().isBlank()) return false;
        // Match on the opaque subscriberId only, never on a phone number. Which app sent it decides the mirror row.
        boolean alerts = alertsAppId != null && !alertsAppId.isBlank() && alertsAppId.equals(n.applicationId());
        Optional<User> user = Optional.empty();
        for (String id : SubscriberIds.candidates(n.subscriberId())) {
            user = alerts ? users.findByAlertsSubscriberId(id) : users.findBySubscriberId(id);
            if (user.isPresent()) break;
        }
        if (user.isEmpty()) return false;
        final User subscriber = user.get();
        Instant at = parse(n.timeStamp());
        var sub = subscriptions.findById(subscriber.getId()).orElseGet(() -> {
            var s = new Subscription();
            s.setLandlordId(subscriber.getId());
            return s;
        });
        if (sub.getStatusUpdatedAt() != null && at.isBefore(sub.getStatusUpdatedAt())) return false; // older than what we hold

        sub.setSubscriberId(alerts ? user.get().getAlertsSubscriberId() : user.get().getSubscriberId());
        sub.setAppKey(alerts ? "ALERTS" : "MAIN");
        sub.setStatus(n.status());
        sub.setStatusUpdatedAt(at);
        sub.setLastConfirmedAt(clock.instant());
        if ("REGISTERED".equals(n.status())) sub.setLastChargedAt(at);
        subscriptions.save(sub);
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
