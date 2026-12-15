package com.southpawn.bari360.tenancy;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SmsSender;
import org.springframework.stereotype.Component;

/** Turns tenancy events into SMS. Texts live in MessageTemplates; a failed SMS never breaks the action. */
@Component
public class SmsTenancyEventListener implements TenancyEventListener {

    private final SmsSender sms;

    public SmsTenancyEventListener(SmsSender sms) {
        this.sms = sms;
    }

    @Override
    public void onRequested(TenancyEvent e) {
        SmsSender.quietly(sms, e.landlordPhone(), MessageTemplates.tenancyRequested(e.flatLabel(), e.buildingName()));
    }

    @Override
    public void onApproved(TenancyEvent e) {
        SmsSender.quietly(sms, e.tenantPhone(),
                MessageTemplates.tenancyApproved(e.flatLabel(), e.buildingName(), e.monthlyRent()));
    }

    @Override
    public void onRejected(TenancyEvent e) {
        SmsSender.quietly(sms, e.tenantPhone(), MessageTemplates.tenancyRejected(e.flatLabel()));
    }
}
