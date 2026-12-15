package com.southpawn.bari360.sms;

import com.southpawn.bari360.auth.User;

/** One keyword command, e.g. "bari360 code". Add a new @Component to add a command; nothing else changes. */
public interface SmsCommand {

    /** The word after the keyword, lower case. */
    String name();

    /** The reply text for a known sender. */
    String reply(User sender);
}
