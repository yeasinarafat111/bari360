package com.southpawn.bari360.technician;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Logs job events without phone numbers or secret codes. */
@Component
public class LoggingJobEventListener implements JobEventListener {
    private static final Logger log = LoggerFactory.getLogger(LoggingJobEventListener.class);

    @Override
    public void onBooked(JobEvent e) {
        log.info("job {} booked: {} ({})", e.jobId(), e.technicianName(), e.trade());
    }

    @Override
    public void onLandlordApprovalNeeded(JobEvent e) {
        log.info("job {} awaiting landlord approval ({})", e.jobId(), e.trade());
    }

    @Override
    public void onLandlordApproved(JobEvent e) {
        log.info("job {} landlord approved ({})", e.jobId(), e.note());
    }

    @Override
    public void onQuoted(JobEvent e) {
        log.info("job {} quoted BDT {}", e.jobId(), e.price());
    }

    @Override
    public void onAccepted(JobEvent e) {
        log.info("job {} accepted; start code issued", e.jobId());
    }

    @Override
    public void onStarted(JobEvent e) {
        log.info("job {} started; finish code issued", e.jobId());
    }

    @Override
    public void onStatusChanged(JobEvent e) {
        log.info("job {} is now {}", e.jobId(), e.status());
    }

    @Override
    public void onClosed(JobEvent e) {
        log.info("job {} closed", e.jobId());
    }

    @Override
    public void onExtraWorkRequested(JobEvent e) {
        log.info("job {} extra work requested (acGasRefill={})", e.jobId(), e.acGasRefill());
    }

    @Override
    public void onExtraWorkDecided(JobEvent e) {
        log.info("job {} extra work decided (approved={})", e.jobId(), e.approved());
    }
}
