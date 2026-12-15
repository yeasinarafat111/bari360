package com.southpawn.bari360.applink.dto;

public record OtpVerifyResponse(String statusCode, String statusDetail, String subscriptionStatus,
                                String subscriberId) {}
