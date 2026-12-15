package com.southpawn.bari360.applink;

/** The Applink status codes this app branches on (see the Applink skill, references/08-status-codes.md). */
public final class ApplinkCodes {
    private ApplinkCodes() {}

    public static final String OK = "S1000";
    public static final String AUTH_FAILED = "E1313";
    public static final String WRONG_OTP = "E1850";
    public static final String OTP_EXPIRED = "E1851";
    /** Not an Applink code: the call itself failed (timeout, bad JSON, network). */
    public static final String CLIENT_ERROR = "E_CLIENT";
}
