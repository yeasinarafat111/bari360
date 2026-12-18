package com.southpawn.bari360.applink;

/** Why an SMS is sent. Only NOTIFICATION is silenced by an opt-out; the other two always go through. */
public enum SmsKind {
    /** Anything the app starts by itself: rent reminders, tenancy and job updates, plan messages. */
    NOTIFICATION,
    /** A sign-in code the person asked for. */
    SIGN_IN,
    /** The answer to a command the person texted us (including stop and start themselves). */
    REPLY
}
