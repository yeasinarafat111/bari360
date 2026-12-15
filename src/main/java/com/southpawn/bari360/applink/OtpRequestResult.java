package com.southpawn.bari360.applink;

/** Outcome of POST /otp/request. referenceNo is only set on success and must stay server-side. */
public record OtpRequestResult(String statusCode, String referenceNo) {
    public boolean ok() {
        return ApplinkCodes.OK.equals(statusCode) && referenceNo != null;
    }
}
