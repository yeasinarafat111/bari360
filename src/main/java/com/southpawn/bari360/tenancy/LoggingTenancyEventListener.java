package com.southpawn.bari360.tenancy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** Logs tenancy events without phone numbers. */
@Component
public class LoggingTenancyEventListener implements TenancyEventListener {
    private static final Logger log = LoggerFactory.getLogger(LoggingTenancyEventListener.class);

    @Override
    public void onRequested(TenancyEvent e) {
        log.info("tenancy {} requested: {} / {}", e.tenancyId(), e.buildingName(), e.flatLabel());
    }

    @Override
    public void onApproved(TenancyEvent e) {
        log.info("tenancy {} approved: {} / {}", e.tenancyId(), e.buildingName(), e.flatLabel());
    }

    @Override
    public void onRejected(TenancyEvent e) {
        log.info("tenancy {} rejected: {} / {}", e.tenancyId(), e.buildingName(), e.flatLabel());
    }
}
