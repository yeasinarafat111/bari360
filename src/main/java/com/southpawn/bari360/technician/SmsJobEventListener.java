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
    public void onLandlordApprovalNeeded(JobEvent e) {
        SmsSender.quietly(sms, e.landlordPhone(),
                MessageTemplates.jobLandlordApprovalNeeded(e.requesterName(), e.trade(), e.jobId()));
    }

    @Override
    public void onLandlordApproved(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(),
                MessageTemplates.jobLandlordApproved(e.trade(), e.jobId(), e.note()));
        SmsSender.quietly(sms, e.technicianPhone(), MessageTemplates.jobBookedTechnician(e.trade()));
    }

    @Override
    public void onQuoted(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(),
                MessageTemplates.jobQuoted(e.technicianName(), e.trade(), e.jobId(), e.price()));
    }

    @Override
    public void onAccepted(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(), MessageTemplates.jobStartCode(e.jobId(), e.code()));
        SmsSender.quietly(sms, e.technicianPhone(),
                MessageTemplates.jobStatus(e.technicianName(), e.trade(), e.status().name()));
    }

    @Override
    public void onStarted(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(), MessageTemplates.jobFinishCode(e.jobId(), e.code()));
    }

    @Override
    public void onStatusChanged(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(),
                MessageTemplates.jobStatus(e.technicianName(), e.trade(), e.status().name()));
    }

    @Override
    public void onClosed(JobEvent e) {
        SmsSender.quietly(sms, e.requesterPhone(), MessageTemplates.jobRatePrompt(e.jobId(), e.technicianName()));
    }

    @Override
    public void onExtraWorkRequested(JobEvent e) {
        String approverPhone = e.landlordPhone() != null ? e.landlordPhone() : e.requesterPhone();
        SmsSender.quietly(sms, approverPhone,
                MessageTemplates.extraWorkRequested(e.jobId(), e.note(), e.price(), e.acGasRefill()));
    }

    @Override
    public void onExtraWorkDecided(JobEvent e) {
        String msg = MessageTemplates.extraWorkDecided(e.jobId(), e.approved(), e.price());
        SmsSender.quietly(sms, e.technicianPhone(), msg);
        SmsSender.quietly(sms, e.requesterPhone(), msg);
        if (e.landlordPhone() != null && !e.landlordPhone().equals(e.requesterPhone())) {
            SmsSender.quietly(sms, e.landlordPhone(), msg);
        }
    }
}
