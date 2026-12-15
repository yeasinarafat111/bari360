package com.southpawn.bari360.technician;

import java.math.BigDecimal;
import java.util.List;

/** Read models for the technician and job pages. */
public final class TechnicianViews {
    private TechnicianViews() {}

    public static final List<String> TRADES = List.of("Plumber", "Electrician", "AC", "Lift", "CCTV", "Solar");

    public record TechnicianCard(Long id, String name, String trade, String area, double rating,
                                 boolean verified, boolean demo) {}

    /** counterpart = the technician (for requesters) or the customer (for technicians). */
    public record JobRow(Long id, String counterpart, String trade, String description, JobStatus status,
                         BigDecimal price) {}

    public enum BookOutcome { BOOKED, NO_SUCH_TECHNICIAN }

    public enum StatusOutcome { CHANGED, NOT_FOUND, NOT_ALLOWED }
}
