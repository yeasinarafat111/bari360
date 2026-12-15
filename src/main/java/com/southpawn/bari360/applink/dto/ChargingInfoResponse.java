package com.southpawn.bari360.applink.dto;

import java.util.List;

public record ChargingInfoResponse(String statusCode, String statusDetail,
                                   List<Entry> destinationResponses) {
    public record Entry(String subscriberId, String subscriptionStatus, String statusCode, String statusDetail) {}
}
