package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SubscriptionService;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * "bari360 unsub": like stop (texts off), and a landlord's plan is also unsubscribed through Applink so the
 * charge ends. Whatever happens with Applink, the texts are already off.
 */
@Component
public class UnsubCommand implements SmsCommand {

    private final SmsPreferenceService preferences;
    private final SubscriptionService plans;

    public UnsubCommand(SmsPreferenceService preferences, SubscriptionService plans) {
        this.preferences = preferences;
        this.plans = plans;
    }

    @Override
    public String name() {
        return "unsub";
    }

    @Override
    public List<String> names() {
        return List.of("unsub", "unsubscribe");
    }

    @Override
    public boolean openToUnknown() {
        return true;
    }

    @Override
    public String reply(User sender) {
        preferences.optOut(sender.getPhone());
        if (sender.getId() == null || sender.getRole() != Role.LANDLORD) return MessageTemplates.optedOut();
        return switch (plans.stopPlan(sender.getId(), sender.getPhone())) {
            case STOPPED -> MessageTemplates.planStoppedAndOptedOut();
            case FAILED -> MessageTemplates.planStopFailed();
        };
    }
}
