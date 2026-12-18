package com.southpawn.bari360.technician;

import java.util.Map;
import java.util.Set;

/** Enforces allowed JobStatus transitions. Every status change must go through this state machine. */
public final class JobStateMachine {

    private static final Map<JobStatus, Set<JobStatus>> ALLOWED = Map.of(
            JobStatus.REQUESTED, Set.of(JobStatus.QUOTED, JobStatus.CANCELLED),
            JobStatus.QUOTED, Set.of(JobStatus.ACCEPTED, JobStatus.CANCELLED),
            JobStatus.ACCEPTED, Set.of(JobStatus.STARTED, JobStatus.CANCELLED),
            JobStatus.STARTED, Set.of(JobStatus.COMPLETED, JobStatus.CANCELLED),
            JobStatus.COMPLETED, Set.of(JobStatus.CLOSED),
            JobStatus.CLOSED, Set.of(),
            JobStatus.CANCELLED, Set.of());

    private JobStateMachine() {}

    public static boolean canTransition(JobStatus from, JobStatus to) {
        if (from == null || to == null) return false;
        return ALLOWED.getOrDefault(from, Set.of()).contains(to);
    }

    public static void requireTransition(JobStatus from, JobStatus to) {
        if (!canTransition(from, to)) {
            throw new IllegalStateException("Cannot change job status from " + from + " to " + to + ".");
        }
    }

    public static Set<JobStatus> nextStates(JobStatus from) {
        return from == null ? Set.of() : ALLOWED.getOrDefault(from, Set.of());
    }
}
