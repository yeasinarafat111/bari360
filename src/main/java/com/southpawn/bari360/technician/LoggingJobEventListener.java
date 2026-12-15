package com.southpawn.bari360.technician;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Logs job events without phone numbers. */
@Component
public class LoggingJobEventListener implements JobEventListener {
    private static final Logger log = LoggerFactory.getLogger(LoggingJobEventListener.class);

    @Override
    public void onBooked(JobEvent e) {
        log.info("job {} booked: {} ({})", e.jobId(), e.technicianName(), e.trade());
    }

    @Override
    public void onStatusChanged(JobEvent e) {
        log.info("job {} is now {}", e.jobId(), e.status());
    }
}
