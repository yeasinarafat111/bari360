package com.southpawn.bari360.applink;

/** What may appear in a log line about a callback. Passwords and bodies never do; numbers are masked. */
public final class LogRedaction {
    private LogRedaction() {}

    /** "tel:8801712345678" -> "***678"; a masked subscriber id -> "sub#a1b2c3". */
    public static String msisdn(String address) {
        return com.southpawn.bari360.auth.SubscriberIds.mask(address);
    }

    /** Keeps only plain characters, so untrusted text cannot forge log lines, and caps the length. */
    public static String plain(String v) {
        if (v == null) return "unknown";
        String s = v.replaceAll("[^A-Za-z0-9_ .-]", "");
        return s.length() > 40 ? s.substring(0, 40) : s;
    }
}
