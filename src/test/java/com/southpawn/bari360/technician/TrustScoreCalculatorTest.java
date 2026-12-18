package com.southpawn.bari360.technician;

import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.Test;

class TrustScoreCalculatorTest {

    @Test
    void freshTechnicianStartsAtFiveAndIsNew() {
        assertEquals(5.0, TrustScoreCalculator.calculate(0.0, 0, 0, 0, 0));
        assertTrue(TrustScoreCalculator.isNewTechnician(0));
        assertTrue(TrustScoreCalculator.isNewTechnician(4));
        assertFalse(TrustScoreCalculator.isNewTechnician(5));
    }

    @Test
    void trustScoreReflectsRatingEvidenceRedosAndDisputes() {
        double perfect = TrustScoreCalculator.calculate(5.0, 10, 0, 0, 10);
        assertEquals(5.0, perfect);

        double low = TrustScoreCalculator.calculate(3.5, 10, 2, 1, 6);
        assertTrue(low < 4.5, "Expected trust score < 4.5, got " + low);

        Technician t = new Technician();
        t.setCompletedJobs(10);
        t.setRating(3.5);
        t.setRatingCount(10);
        t.setTrustScore(low);
        assertTrue(TrustScoreCalculator.isUnderReview(t));

        Technician clean = new Technician();
        clean.setCompletedJobs(10);
        clean.setRating(4.9);
        clean.setRatingCount(10);
        clean.setTrustScore(4.9);
        assertFalse(TrustScoreCalculator.isUnderReview(clean));
    }
}
