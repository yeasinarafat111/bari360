package com.southpawn.bari360.auth;

/** Phone number formats. A phone identifies an account; it is never used to address Applink (see SubscriberIds). */
public final class PhoneNumbers {
    private PhoneNumbers() {}

    /** Accepts 01XXXXXXXXX, 8801XXXXXXXXX, +8801XXXXXXXXX. Returns 8801XXXXXXXXX or null. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String p = raw.replaceAll("[\\s-]", "");
        if (p.startsWith("+")) p = p.substring(1);
        if (p.matches("01\\d{9}")) p = "88" + p;
        return p.matches("8801\\d{9}") ? p : null;
    }
}
