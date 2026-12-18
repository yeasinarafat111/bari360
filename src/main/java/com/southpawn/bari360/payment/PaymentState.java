package com.southpawn.bari360.payment;

import java.util.Set;

/**
 * The life of one payment. Every move is checked here and written to the audit table by PaymentLedger.
 * <pre>
 * AWAITING_PAYMENT -> PAID_HELD -> RELEASE_DUE -> RELEASED
 *                        |              ^
 *                        v              |
 *                     DISPUTED ---------+--> REFUNDED
 *                        |
 *                        +--> REDO_ORDERED -> RELEASE_DUE (when the redo job is closed)
 * </pre>
 */
public enum PaymentState {
    AWAITING_PAYMENT, PAID_HELD, DISPUTED, RELEASE_DUE, RELEASED, REFUNDED, REDO_ORDERED;

    public Set<PaymentState> next() {
        return switch (this) {
            case AWAITING_PAYMENT -> Set.of(PAID_HELD);
            case PAID_HELD -> Set.of(RELEASE_DUE, DISPUTED);
            case DISPUTED -> Set.of(RELEASE_DUE, REFUNDED, REDO_ORDERED);
            case REDO_ORDERED -> Set.of(RELEASE_DUE);
            case RELEASE_DUE -> Set.of(RELEASED);
            case RELEASED, REFUNDED -> Set.of();
        };
    }

    public boolean canMoveTo(PaymentState to) {
        return next().contains(to);
    }

    public boolean isFinal() {
        return next().isEmpty();
    }
}
