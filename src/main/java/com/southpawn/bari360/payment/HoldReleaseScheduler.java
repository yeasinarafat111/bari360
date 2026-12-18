package com.southpawn.bari360.payment;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Every hour: held payments whose 3 days are over (and that have no open dispute) become RELEASE_DUE. */
@Component
public class HoldReleaseScheduler {

    private final PaymentService payments;

    public HoldReleaseScheduler(PaymentService payments) {
        this.payments = payments;
    }

    @Scheduled(cron = "0 5 * * * *", zone = "Asia/Dhaka")
    public void run() {
        payments.releaseOverdueHolds();
    }
}
