package com.southpawn.bari360.applink;

/** Outcome of POST /otp/verify: the Applink statusCode and, on success, the subscriptionStatus. */
public record OtpVerifyResult(String statusCode, String subscriptionStatus) {
    public boolean ok() {
        return ApplinkCodes.OK.equals(statusCode);
    }
}
