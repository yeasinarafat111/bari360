package com.southpawn.bari360.sms;

import com.southpawn.bari360.auth.User;

/** Extension for SMS commands that take arguments after the command word (e.g. "bari360 rate 5 4"). */
public interface ParameterizedSmsCommand extends SmsCommand {

    String reply(User sender, String[] args);

    /** True when the sender does not need a Bari360 account (e.g. reference confirmation). */
    default boolean allowsUnregistered() {
        return false;
    }

    /** Called when allowsUnregistered() is true, using the sender's normalised phone. */
    default String replyByPhone(String phone, String[] args) {
        return null;
    }

    @Override
    default String reply(User sender) {
        return reply(sender, new String[0]);
    }
}
