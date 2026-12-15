package com.southpawn.bari360.technician;

public record JobEvent(Long jobId, String requesterPhone, String technicianPhone, String technicianName,
                       String trade, JobStatus status) {}
