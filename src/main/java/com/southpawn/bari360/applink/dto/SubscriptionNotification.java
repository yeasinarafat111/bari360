package com.southpawn.bari360.applink.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Body of POST /subscription/notify. It carries the API password, so toString() never prints it. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SubscriptionNotification(String applicationId, String password, String subscriberId, String status,
                                       String timeStamp, String frequency) {
    @Override
    public String toString() {
        return "SubscriptionNotification[status=" + status + "]";
    }
}
