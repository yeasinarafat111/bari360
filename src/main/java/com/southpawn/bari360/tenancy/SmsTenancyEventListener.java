package com.southpawn.bari360.tenancy;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.notify.Notifier;
import org.springframework.stereotype.Component;

/** Turns tenancy events into SMS. Texts live in MessageTemplates; a failed SMS never breaks the action. */
@Component
public class SmsTenancyEventListener implements TenancyEventListener {

    private final Notifier notifier;

    public SmsTenancyEventListener(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void onRequested(TenancyEvent e) {
        notifier.notify(e.landlordPhone(), MessageTemplates.tenancyRequested(e.flatLabel(), e.buildingName()));
    }

    @Override
    public void onApproved(TenancyEvent e) {
        notifier.notify(e.tenantPhone(),
                MessageTemplates.tenancyApproved(e.flatLabel(), e.buildingName(), e.monthlyRent()));
    }

    @Override
    public void onRejected(TenancyEvent e) {
        notifier.notify(e.tenantPhone(), MessageTemplates.tenancyRejected(e.flatLabel()));
    }
}
