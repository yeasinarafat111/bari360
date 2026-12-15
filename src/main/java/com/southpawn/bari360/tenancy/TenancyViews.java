package com.southpawn.bari360.tenancy;

import java.math.BigDecimal;
import java.util.List;

/** Read models for the tenancy pages. */
public final class TenancyViews {
    private TenancyViews() {}

    public record FlatOption(Long id, String label, BigDecimal rent, boolean available) {}

    public record BuildingMatch(Long id, String name, String bariCode, String addressNote, List<FlatOption> flats) {}

    public record RequestRow(Long id, String tenantName, String tenantPhone, String buildingName, String flatLabel,
                             BigDecimal rent, TenancyStatus status, String requestedOn) {
        public boolean pending() { return status == TenancyStatus.REQUESTED; }
    }

    public record LandlordRequests(int flats, int tenants, int pending, List<RequestRow> rows) {}

    /** Landlord contact is non-null only when the tenancy is APPROVED. */
    public record TenantHome(TenancyStatus status, String buildingName, String bariCode, String flatLabel,
                             BigDecimal rent, String landlordName, String landlordPhone) {
        public boolean approved() { return status == TenancyStatus.APPROVED; }
    }

    public enum RequestOutcome { SENT, NO_SUCH_FLAT, FLAT_TAKEN, ALREADY_HAS_TENANCY }

    public enum DecisionOutcome { APPROVED, REJECTED, NOT_FOUND, NOT_PENDING, FLAT_TAKEN }
}
