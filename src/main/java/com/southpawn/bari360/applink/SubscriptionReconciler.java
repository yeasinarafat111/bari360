package com.southpawn.bari360.applink;

import java.time.Clock;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Every 6 hours, asks Applink (getSubscriberChargingInfo) about each landlord we think is active or
 * blocked, and fixes the local mirror if a notification was missed. This is the ONLY scheduled path that
 * calls Applink for entitlement; page loads never do.
 */
@Service
public class SubscriptionReconciler {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionReconciler.class);
    static final List<String> WATCHED = List.of("REGISTERED", "TRIAL", "TEMPORARY_BLOCKED");

    private final SubscriptionRepository subscriptions;
    private final ApplinkClient applink;
    private final org.springframework.beans.factory.ObjectProvider<ApplinkClient> alertsClient;
    private final Clock clock;

    @org.springframework.beans.factory.annotation.Autowired
    public SubscriptionReconciler(SubscriptionRepository subscriptions, ApplinkClient applink,
                                  @org.springframework.beans.factory.annotation.Qualifier("alertsApplinkClient")
                                  org.springframework.beans.factory.ObjectProvider<ApplinkClient> alertsClient, Clock clock) {
        this.subscriptions = subscriptions;
        this.applink = applink;
        this.alertsClient = alertsClient;
        this.clock = clock;
    }

    public SubscriptionReconciler(SubscriptionRepository subscriptions, ApplinkClient applink, Clock clock) {
        this(subscriptions, applink, new org.springframework.beans.factory.ObjectProvider<>() {
            @Override public ApplinkClient getObject() { return null; }
            @Override public ApplinkClient getIfAvailable() { return null; }
            @Override public ApplinkClient getIfUnique() { return null; }
        }, clock);
    }

    @Scheduled(fixedRateString = "PT6H", initialDelayString = "PT10M")
    public void scheduled() {
        reconcile();
    }

    /** Returns how many rows were confirmed. A failed lookup leaves the row untouched. */
    @Transactional
    public int reconcile() {
        int confirmed = 0;
        for (var sub : subscriptions.findByStatusIn(WATCHED)) {
            if (sub.getSubscriberId() == null) continue;
            ApplinkClient client = "ALERTS".equals(sub.getAppKey()) ? alertsClient.getIfAvailable() : applink;
            if (client == null) continue;
            String status = client.getSubscriberChargingInfo(sub.getSubscriberId());
            if (status == null) continue; // Applink unreachable: keep what we have, try again next run
            var now = clock.instant();
            if (!status.equals(sub.getStatus())) {
                sub.setStatus(status);
                sub.setStatusUpdatedAt(now);
            }
            sub.setLastConfirmedAt(now);
            subscriptions.save(sub);
            confirmed++;
        }
        log.info("subscription reconcile confirmed={}", confirmed);
        return confirmed;
    }
}
