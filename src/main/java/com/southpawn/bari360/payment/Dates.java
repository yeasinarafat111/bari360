package com.southpawn.bari360.payment;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** Dates shown to people, in Dhaka time. */
public final class Dates {
    private Dates() {}

    private static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");
    private static final DateTimeFormatter DAY = DateTimeFormatter.ofPattern("d MMM yyyy", Locale.ENGLISH).withZone(DHAKA);
    private static final DateTimeFormatter DAY_TIME = DateTimeFormatter.ofPattern("d MMM yyyy, h:mm a", Locale.ENGLISH).withZone(DHAKA);

    public static String day(Instant t) {
        return t == null ? "" : DAY.format(t);
    }

    public static String dayTime(Instant t) {
        return t == null ? "" : DAY_TIME.format(t);
    }
}
