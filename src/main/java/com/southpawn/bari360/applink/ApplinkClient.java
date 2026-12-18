package com.southpawn.bari360.applink;

/** Applink calls. Success is always decided by statusCode (S1000), never by HTTP 200. */
public interface ApplinkClient {

    /** POST /sms/send. Returns the Applink statusCode (S1000 = success). */
    String sendSms(String msisdn, String message);

    /** POST /otp/request. On success carries the referenceNo to use for verify. */
    OtpRequestResult requestOtp(String msisdn);

    /** POST /otp/verify with the same referenceNo. Carries the statusCode (E1850 wrong, E1851 expired). */
    OtpVerifyResult verifyOtp(String referenceNo, String otp);

    /** POST /subscription/getSubscriberChargingInfo. Returns status, e.g. REGISTERED / TEMPORARY_BLOCKED. */
    String getSubscriberChargingInfo(String msisdn);

    /** POST /subscription/send with action "0": unregisters the subscriber. Safe to repeat. Decide by the returned subscriptionStatus. */
    SubscriptionActionResult unsubscribe(String msisdn);
}
