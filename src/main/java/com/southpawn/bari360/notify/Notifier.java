package com.southpawn.bari360.notify;

/**
 * The only way application code tells a person something. Callers say who (by phone, which identifies the account)
 * and what; which channels carry it is decided here, not by the caller.
 */
public interface Notifier {
    /** Returns true if at least one channel delivered. Never throws: a notification must not break a user action. */
    boolean notify(String phone, String text, String link);

    default boolean notify(String phone, String text) {
        return notify(phone, text, null);
    }
}
