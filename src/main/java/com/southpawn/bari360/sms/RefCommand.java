package com.southpawn.bari360.sms;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.technician.TechnicianOnboardingService;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Handles "bari360 ref <code> yes" from a technician's reference phone (registered or not). */
@Component
public class RefCommand implements ParameterizedSmsCommand {
    public static final String NAME = "ref";

    private final TechnicianOnboardingService onboarding;

    public RefCommand(TechnicianOnboardingService onboarding) {
        this.onboarding = onboarding;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public boolean allowsUnregistered() {
        return true;
    }

    @Override
    public String reply(User sender, String[] args) {
        return replyByPhone(sender.getPhone(), args);
    }

    @Override
    public String replyByPhone(String phone, String[] args) {
        if (args == null || args.length < 2 || !"yes".equalsIgnoreCase(args[1])) {
            return MessageTemplates.referenceInvalid();
        }
        String code = args[0].trim().toUpperCase(Locale.ROOT);
        boolean ok = onboarding.confirmReference(phone, code);
        return ok ? MessageTemplates.referenceConfirmed(code) : MessageTemplates.referenceInvalid();
    }
}
