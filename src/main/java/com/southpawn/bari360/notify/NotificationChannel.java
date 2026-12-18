package com.southpawn.bari360.notify;

import com.southpawn.bari360.auth.User;

/** One way to reach a user. Channels never throw: a failed delivery returns false. */
public interface NotificationChannel {
    /** True when the message was delivered (SMS: accepted by Applink; in-app: stored). */
    boolean deliver(User recipient, String text, String link);
}
