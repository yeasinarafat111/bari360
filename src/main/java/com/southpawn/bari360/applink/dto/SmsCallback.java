package com.southpawn.bari360.applink.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Delivery report (/sms/report). Carries no applicationId in Applink's published payload, but we accept one. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SmsCallback(String applicationId, String deliveryStatus, String requestId, String destinationAddress,
                          String timeStamp) {
    @Override
    public String toString() {
        return "SmsCallback[requestId=" + requestId + ", deliveryStatus=" + deliveryStatus + "]";
    }
}
