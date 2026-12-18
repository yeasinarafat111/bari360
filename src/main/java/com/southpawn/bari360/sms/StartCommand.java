package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.User;
import org.springframework.stereotype.Component;

/** "bari360 start": turn the SMS back on after "stop". It does not re-subscribe a landlord plan (that needs a fresh consent). */
@Component
public class StartCommand implements SmsCommand {

    private final SmsPreferenceService preferences;

    public StartCommand(SmsPreferenceService preferences) {
        this.preferences = preferences;
    }

    @Override
    public String name() {
        return "start";
    }

    @Override
    public boolean openToUnknown() {
        return true;
    }

    @Override
    public String reply(User sender) {
        preferences.optIn(sender.smsAddress());
        return MessageTemplates.optedIn();
    }
}
