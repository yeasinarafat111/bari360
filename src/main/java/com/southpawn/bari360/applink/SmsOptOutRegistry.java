package com.southpawn.bari360.applink;

/** Who asked us to stop texting them. Implemented in the sms package; the sender only needs the question. */
public interface SmsOptOutRegistry {

    boolean isOptedOut(String phone);
}
