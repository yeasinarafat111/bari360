package com.southpawn.bari360.technician;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SmsSender;
import org.springframework.stereotype.Component;

/** Turns job events into SMS. Texts live in MessageTemplates; a failed SMS never breaks the action. */
@Component
public class SmsJobEventListener implements JobEventListener {

    private final SmsSender sms;

    public SmsJobEventListener(SmsSender sms) {
        this.sms = sms;
    }

    @Override
    public void onBooked(JobEvent e) {
        SmsSender.quietly(sms, e.technicianPhone(), MessageTemplates.jobBookedTechnician(e.trade()));
        SmsSender.quietly(sms, e.requesterPhone(), MessageTemplates.jobBookedRequester(e.technicianName(), e.trade()));
    }

    @Override
    public void onStatusChanged(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(),
                MessageTemplates.jobStatus(e.technicianName(), e.trade(), e.status().name()));
    }
}
