package com.southpawn.bari360.technician;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.notify.Notifier;
import org.springframework.stereotype.Component;

/** Turns job events into SMS. Texts live in MessageTemplates; a failed SMS never breaks the action. */
@Component
public class SmsJobEventListener implements JobEventListener {

    private final Notifier notifier;

    public SmsJobEventListener(Notifier notifier) {
        this.notifier = notifier;
    }

    @Override
    public void onBooked(JobEvent e) {
        notifier.notify(e.technicianPhone(), MessageTemplates.jobBookedTechnician(e.trade()));
        notifier.notify(e.requesterPhone(), MessageTemplates.jobBookedRequester(e.technicianName(), e.trade()));
    }

    @Override
    public void onLandlordApprovalNeeded(JobEvent e) {
        notifier.notify(e.landlordPhone(),
                MessageTemplates.jobLandlordApprovalNeeded(e.requesterName(), e.trade(), e.jobId()));
    }

    @Override
    public void onLandlordApproved(JobEvent e) {
        notifier.notify(e.requesterPhone(),
                MessageTemplates.jobLandlordApproved(e.trade(), e.jobId(), e.note()));
        notifier.notify(e.technicianPhone(), MessageTemplates.jobBookedTechnician(e.trade()));
    }

    @Override
    public void onQuoted(JobEvent e) {
        notifier.notify(e.requesterPhone(),
                MessageTemplates.jobQuoted(e.technicianName(), e.trade(), e.jobId(), e.price()));
    }

    @Override
    public void onAccepted(JobEvent e) {
        notifier.notify(e.requesterPhone(), MessageTemplates.jobStartCode(e.jobId(), e.code()));
        notifier.notify(e.technicianPhone(),
                MessageTemplates.jobStatus(e.technicianName(), e.trade(), e.status().name()));
    }

    @Override
    public void onStarted(JobEvent e) {
        notifier.notify(e.requesterPhone(), MessageTemplates.jobFinishCode(e.jobId(), e.code()));
    }

    @Override
    public void onStatusChanged(JobEvent e) {
        notifier.notify(e.requesterPhone(),
                MessageTemplates.jobStatus(e.technicianName(), e.trade(), e.status().name()));
    }

    @Override
    public void onClosed(JobEvent e) {
        notifier.notify(e.requesterPhone(), MessageTemplates.jobRatePrompt(e.jobId(), e.technicianName()));
    }

    @Override
    public void onExtraWorkRequested(JobEvent e) {
        String approverPhone = e.landlordPhone() != null ? e.landlordPhone() : e.requesterPhone();
        notifier.notify(approverPhone,
                MessageTemplates.extraWorkRequested(e.jobId(), e.note(), e.price(), e.acGasRefill()));
    }

    @Override
    public void onExtraWorkDecided(JobEvent e) {
        String msg = MessageTemplates.extraWorkDecided(e.jobId(), e.approved(), e.price());
        notifier.notify(e.technicianPhone(), msg);
        notifier.notify(e.requesterPhone(), msg);
        if (e.landlordPhone() != null && !e.landlordPhone().equals(e.requesterPhone())) {
            notifier.notify(e.landlordPhone(), msg);
        }
    }
}
