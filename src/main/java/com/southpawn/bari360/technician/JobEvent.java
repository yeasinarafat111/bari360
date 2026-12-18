package com.southpawn.bari360.technician;

import java.math.BigDecimal;

public record JobEvent(
        Long jobId,
        String requesterPhone,
        String requesterName,
        String technicianPhone,
        String technicianName,
        String landlordPhone,
        String trade,
        JobStatus status,
        BigDecimal price,
        String code,
        String note,
        boolean acGasRefill,
        boolean approved) {

    /** Backwards-friendly factory for simple status/booking events. */
    public static JobEvent simple(Long jobId, String requesterPhone, String technicianPhone,
                                  String technicianName, String trade, JobStatus status) {
        return new JobEvent(jobId, requesterPhone, "Customer", technicianPhone, technicianName,
                null, trade, status, null, null, null, false, false);
    }
}
