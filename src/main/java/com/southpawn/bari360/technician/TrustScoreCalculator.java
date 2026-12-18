package com.southpawn.bari360.technician;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Pure domain calculator for technician trust score (0.0 - 5.0):
 * weighted rating (55%), evidence completeness (20%), low redo rate (15%), and dispute record (10%).
 */
public final class TrustScoreCalculator {
    public static final double UNDER_REVIEW_THRESHOLD = 4.5;
    public static final int NEW_TECHNICIAN_JOB_LIMIT = 5;

    private TrustScoreCalculator() {}

    public static double calculate(double avgRating, int completedJobs, int redoCount, int disputeLosses,
                                   int evidenceCompleteJobs) {
        if (completedJobs <= 0 && avgRating <= 0.0) {
            return 5.0;
        }
        double ratingPart = clamp(avgRating > 0.0 ? avgRating : 5.0, 0.0, 5.0);
        double evidencePart = completedJobs > 0
                ? 5.0 * clamp((double) evidenceCompleteJobs / completedJobs, 0.0, 1.0)
                : 5.0;
        double redoPart = completedJobs > 0
                ? 5.0 * clamp(1.0 - ((double) redoCount / completedJobs), 0.0, 1.0)
                : 5.0;
        double disputePart = completedJobs > 0
                ? 5.0 * clamp(1.0 - (2.0 * disputeLosses / completedJobs), 0.0, 1.0)
                : 5.0;

        double weighted = (ratingPart * 0.55) + (evidencePart * 0.20) + (redoPart * 0.15) + (disputePart * 0.10);
        return BigDecimal.valueOf(clamp(weighted, 0.0, 5.0))
                .setScale(2, RoundingMode.HALF_UP)
                .doubleValue();
    }

    public static double calculate(Technician t) {
        return calculate(t.getRating(), t.getCompletedJobs(), t.getRedoCount(),
                t.getDisputeLosses(), t.getEvidenceCompleteJobs());
    }

    public static boolean isUnderReview(Technician t) {
        boolean hasHistory = t.getCompletedJobs() > 0 || t.getRatingCount() > 0 || t.getRating() > 0.0;
        return hasHistory && t.getTrustScore() < UNDER_REVIEW_THRESHOLD;
    }

    public static boolean isNewTechnician(int completedJobs) {
        return completedJobs < NEW_TECHNICIAN_JOB_LIMIT;
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
