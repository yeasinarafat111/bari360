package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.User;
import org.springframework.stereotype.Component;

/** "bari360 help", and the answer to anything we do not understand. */
@Component
public class HelpCommand implements SmsCommand {

    public static final String NAME = "help";

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public String reply(User sender) {
        return MessageTemplates.helpText();
    }
}
