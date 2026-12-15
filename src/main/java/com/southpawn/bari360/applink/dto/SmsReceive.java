package com.southpawn.bari360.applink.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** An inbound (MO) SMS: what a subscriber sent to short code 21213. The text is never logged. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record SmsReceive(String applicationId, String sourceAddress, String message, String requestId) {
    @Override
    public String toString() {
        return "SmsReceive[requestId=" + requestId + "]";
    }
}
