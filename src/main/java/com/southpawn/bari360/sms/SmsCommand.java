package com.southpawn.bari360.sms;

import com.southpawn.bari360.auth.User;
import java.util.List;

/** One keyword command, e.g. "bari360 code". Add a new @Component to add a command; nothing else changes. */
public interface SmsCommand {

    /** The word after the keyword, lower case. */
    String name();

    /** Every word that runs this command (the name plus any aliases). */
    default List<String> names() {
        return List.of(name());
    }

    /** True for commands that must also work for a number that has not signed up (opt-out words). */
    default boolean openToUnknown() {
        return false;
    }

    /** The reply text for a sender. For an unknown number the User is unsaved and carries only the phone. */
    String reply(User sender);
}
