package com.southpawn.bari360.applink.dto;

public record OtpVerifyRequest(String applicationId, String password, String referenceNo, String otp) {}
