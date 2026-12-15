package com.southpawn.bari360.rent;

import java.math.BigDecimal;
import java.util.List;

/** Read models for the rent pages. */
public final class RentViews {
    private RentViews() {}

    public record LandlordRentRow(Long recordId, Long tenancyId, String tenantName, String flatLabel,
                                  String buildingName, BigDecimal amount, boolean paid, String paidOn) {}

    public record LandlordRent(String month, int due, BigDecimal collected, List<LandlordRentRow> rows) {
        /** One row per approved tenant. */
        public int tenants() { return rows.size(); }
    }

    public record TenantRentRow(String month, BigDecimal amount, boolean paid, String paidOn) {}

    public enum PaidOutcome { PAID, ALREADY_PAID, NOT_FOUND }

    public enum ReminderOutcome { SENT, SMS_FAILED, NOTHING_DUE, NOT_FOUND }
}
