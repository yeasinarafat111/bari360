package com.southpawn.bari360.applink.dto;

import java.util.List;

public record SmsSendResponse(String statusCode, String statusDetail, String requestId,
                              List<Destination> destinationResponses) {
    public record Destination(String address, String messageId, String statusCode, String statusDetail) {}
}
