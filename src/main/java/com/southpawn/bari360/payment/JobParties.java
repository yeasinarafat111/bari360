package com.southpawn.bari360.payment;

/** The people and trade behind one job, for texts and pages. Phones may be null. */
public record JobParties(Long jobId, Long customerId, String customerName, String customerPhone,
                         Long technicianId, Long technicianUserId, String technicianName, String technicianPhone,
                         String trade) {}
