package com.southpawn.bari360.applink.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** The only fields we read from /sms/report and /sms/receive bodies. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SmsCallback(String applicationId, String deliveryStatus) {
    @Override
    public String toString() {
        return "SmsCallback[deliveryStatus=" + deliveryStatus + "]";
    }
}
