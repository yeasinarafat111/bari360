package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.User;
import java.util.List;
import org.springframework.stereotype.Component;

/** "bari360 stop" (or "off"): no more non-essential SMS. Sign-in codes and replies to the person's own commands still go out. */
@Component
public class StopCommand implements SmsCommand {

    private final SmsPreferenceService preferences;

    public StopCommand(SmsPreferenceService preferences) {
        this.preferences = preferences;
    }

    @Override
    public String name() {
        return "stop";
    }

    @Override
    public List<String> names() {
        return List.of("stop", "off");
    }

    @Override
    public boolean openToUnknown() {
        return true; // an opt-out must work for every number
    }

    @Override
    public String reply(User sender) {
        preferences.optOut(sender.smsAddress());
        return MessageTemplates.optedOut();
    }
}
