package com.southpawn.bari360.payment;

import com.southpawn.bari360.technician.ExtraWorkRequest;
import com.southpawn.bari360.technician.ExtraWorkRequestRepository;
import com.southpawn.bari360.technician.ExtraWorkStatus;
import com.southpawn.bari360.technician.Job;
import com.southpawn.bari360.technician.JobEvent;
import com.southpawn.bari360.technician.JobEventListener;
import com.southpawn.bari360.technician.JobRepository;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/**
 * Connects the job lifecycle to payments without the job code knowing about money:
 * accepted quote -> a payment awaiting money; approved extra work -> a second payment; closed job -> the 3-day hold starts.
 */
@Component
public class PaymentJobEventListener implements JobEventListener {

    private final PaymentService payments;
    private final JobRepository jobs;
    private final ExtraWorkRequestRepository extras;

    public PaymentJobEventListener(PaymentService payments, JobRepository jobs, ExtraWorkRequestRepository extras) {
        this.payments = payments;
        this.jobs = jobs;
        this.extras = extras;
    }

    @Override
    public void onBooked(JobEvent e) {}

    @Override
    public void onStatusChanged(JobEvent e) {}

    @Override
    public void onAccepted(JobEvent e) {
        jobs.findById(e.jobId()).filter(j -> j.getPrice() != null && j.getPrice().signum() > 0)
                .ifPresent(j -> payments.createForJob(j, new Actor(null, "CUSTOMER")));
    }

    @Override
    public void onExtraWorkDecided(JobEvent e) {
        if (!e.approved()) return;
        Job job = jobs.findById(e.jobId()).orElse(null);
        if (job == null) return;
        for (ExtraWorkRequest x : extras.findByJobIdOrderByCreatedAtDesc(job.getId())) {
            if (x.getStatus() == ExtraWorkStatus.APPROVED && x.getPrice() != null && x.getPrice().compareTo(BigDecimal.ZERO) > 0) {
                payments.createForExtra(job, x.getId(), x.getPrice(), new Actor(x.getDecidedByUserId(), "CUSTOMER"));
            }
        }
    }

    @Override
    public void onClosed(JobEvent e) {
        jobs.findById(e.jobId()).ifPresent(payments::onJobClosed);
    }
}
