package com.southpawn.bari360.applink;

/**
 * Outcome of a register/unregister call. S1000 only means the request was processed, so what matters is the
 * resulting subscriptionStatus. Applink's own sample returns "UNREGISTERED." with a trailing dot; it is normalised here.
 */
public record SubscriptionActionResult(String statusCode, String subscriptionStatus) {

    public boolean ok() {
        return ApplinkCodes.OK.equals(statusCode);
    }

    /** True only when Applink says the subscriber is now unregistered. */
    public boolean unregistered() {
        return ok() && "UNREGISTERED".equals(normalized());
    }

    String normalized() {
        return subscriptionStatus == null ? "" : subscriptionStatus.trim().replaceAll("[.\\s]+$", "").toUpperCase(java.util.Locale.ROOT);
    }
}
