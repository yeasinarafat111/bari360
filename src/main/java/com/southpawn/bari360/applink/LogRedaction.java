package com.southpawn.bari360.applink;

/** What may appear in a log line about a callback. Passwords and bodies never do; numbers are masked. */
public final class LogRedaction {
    private LogRedaction() {}

    /** "tel:8801712345678" -> "***678". */
    public static String msisdn(String address) {
        if (address == null || address.isBlank()) return "unknown";
        String digits = address.replaceAll("\\D", "");
        return digits.length() < 3 ? "***" : "***" + digits.substring(digits.length() - 3);
    }

    /** Keeps only plain characters, so untrusted text cannot forge log lines, and caps the length. */
    public static String plain(String v) {
        if (v == null) return "unknown";
        String s = v.replaceAll("[^A-Za-z0-9_ .-]", "");
        return s.length() > 40 ? s.substring(0, 40) : s;
    }
}
