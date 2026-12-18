package com.southpawn.bari360.payment;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Money is always BigDecimal. This only formats it for screens and texts. */
public final class Money {
    private Money() {}

    public static final BigDecimal MAX = new BigDecimal("10000000");

    /** 1500.00 -> "BDT 1,500"; 1500.50 -> "BDT 1,500.50". */
    public static String format(BigDecimal amount) {
        if (amount == null) return "BDT 0";
        BigDecimal a = amount.setScale(2, RoundingMode.HALF_UP);
        boolean whole = a.stripTrailingZeros().scale() <= 0;
        return "BDT " + (whole ? String.format("%,d", a.longValue()) : String.format("%,.2f", a));
    }

    /** Parses what a person typed: digits with an optional 1-2 decimals. Null when it is not a usable positive amount. */
    public static BigDecimal parse(String raw) {
        if (raw == null) return null;
        String s = raw.trim().replace(",", "");
        if (!s.matches("\\d{1,8}(\\.\\d{1,2})?")) return null;
        BigDecimal v = new BigDecimal(s).setScale(2, RoundingMode.UNNECESSARY);
        return v.signum() > 0 && v.compareTo(MAX) <= 0 ? v : null;
    }
}
