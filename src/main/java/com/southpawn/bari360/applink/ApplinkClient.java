package com.southpawn.bari360.applink;

/** Stub: signatures only. Implementation comes later, following the Applink skill. */
public interface ApplinkClient {

    /** POST /sms/send. Returns the Applink statusCode (S1000 = success). */
    String sendSms(String msisdn, String message);

    /** POST /otp/request. Returns the referenceNo to use for verify. */
    String requestOtp(String msisdn);

    /** POST /otp/verify with the same referenceNo. Returns true when statusCode is S1000. */
    boolean verifyOtp(String referenceNo, String otp);

    /** POST /subscription/getSubscriberChargingInfo. Returns status, e.g. REGISTERED / TEMPORARY_BLOCKED. */
    String getSubscriberChargingInfo(String msisdn);
}
