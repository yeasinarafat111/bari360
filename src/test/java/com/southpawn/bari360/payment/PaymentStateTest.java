package com.southpawn.bari360.payment;

import static com.southpawn.bari360.payment.PaymentState.*;
import static org.junit.jupiter.api.Assertions.*;

import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;

/** The whole state machine, every pair of states. */
class PaymentStateTest {

    static final Map<PaymentState, Set<PaymentState>> ALLOWED = Map.of(
            AWAITING_PAYMENT, Set.of(PAID_HELD),
            PAID_HELD, Set.of(RELEASE_DUE, DISPUTED),
            DISPUTED, Set.of(RELEASE_DUE, REFUNDED, REDO_ORDERED),
            REDO_ORDERED, Set.of(RELEASE_DUE),
            RELEASE_DUE, Set.of(RELEASED),
            RELEASED, Set.of(),
            REFUNDED, Set.of());

    @Test
    void everyPairOfStatesIsAllowedOrRefusedAsDrawn() {
        for (PaymentState from : values()) {
            for (PaymentState to : values()) {
                assertEquals(ALLOWED.get(from).contains(to), from.canMoveTo(to), from + " -> " + to);
            }
        }
    }

    @Test
    void releasedAndRefundedAreFinal() {
        assertTrue(RELEASED.isFinal());
        assertTrue(REFUNDED.isFinal());
        assertFalse(PAID_HELD.isFinal());
    }
}
