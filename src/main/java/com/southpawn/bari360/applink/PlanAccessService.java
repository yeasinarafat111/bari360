package com.southpawn.bari360.applink;

import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * May this landlord use landlord-only features? Reads ONLY the local subscriptions table. It never calls
 * Applink, so a page load or login cannot be slowed or broken by Applink. The table is kept current by the
 * subscriber notification, the OTP verify and SubscriptionReconciler.
 */
@Service
public class PlanAccessService {

    public enum Access { ALLOWED, BLOCKED, NEEDS_PLAN }

    private final SubscriptionRepository subscriptions;

    public PlanAccessService(SubscriptionRepository subscriptions) {
        this.subscriptions = subscriptions;
    }

    @Transactional(readOnly = true)
    public Access accessFor(Long landlordId) {
        String status = subscriptions.findById(landlordId).map(Subscription::getStatus).orElse(null);
        if (status == null) return Access.NEEDS_PLAN;
        if (Set.of("REGISTERED", "TRIAL").contains(status)) return Access.ALLOWED;
        if ("TEMPORARY_BLOCKED".equals(status)) return Access.BLOCKED;
        return Access.NEEDS_PLAN;
    }
}
