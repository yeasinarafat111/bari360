package com.southpawn.bari360.payment;

/** Payout numbers are shown with only the last 4 characters, except to admin. */
public final class Masking {
    private Masking() {}

    public static String mask(String account) {
        if (account == null || account.isBlank()) return "";
        String a = account.trim();
        if (a.length() <= 4) return "••••";
        return "•".repeat(Math.min(a.length() - 4, 8)) + a.substring(a.length() - 4);
    }
}
