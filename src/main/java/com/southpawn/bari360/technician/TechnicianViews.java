package com.southpawn.bari360.technician;

import java.math.BigDecimal;
import java.util.List;

/** Read models for the technician, job, and admin pages. */
public final class TechnicianViews {
    private TechnicianViews() {}

    public static final List<String> TRADES = List.of("Plumber", "Electrician", "AC", "Lift", "CCTV", "Solar");

    public record TechnicianCard(
            Long id,
            String name,
            String trade,
            String area,
            double rating,
            double trustScore,
            int completedJobs,
            boolean isNew,
            boolean underReview,
            boolean verified,
            boolean demo,
            VerificationStatus status) {}

    /** counterpart = the technician (for requesters/landlords) or the customer (for technicians). */
    public record JobRow(
            Long id,
            String counterpart,
            String trade,
            String description,
            JobStatus status,
            LandlordApproval landlordApproval,
            BigDecimal price,
            Integer rating) {}

    public enum BookOutcome { BOOKED, NO_SUCH_TECHNICIAN }
}
