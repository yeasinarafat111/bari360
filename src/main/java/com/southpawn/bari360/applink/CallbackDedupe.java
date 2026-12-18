package com.southpawn.bari360.applink;

/** Remembers which callbacks were already handled, so a redelivery is acknowledged but not processed twice. */
public interface CallbackDedupe {

    /** True the first time this (type, key) is seen within the retention window; false for a duplicate. */
    boolean firstTime(String type, String key);
}
