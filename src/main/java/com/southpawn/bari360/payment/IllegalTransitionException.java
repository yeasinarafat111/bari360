package com.southpawn.bari360.payment;

/** A payment was asked to make a move the state machine does not allow. */
public class IllegalTransitionException extends IllegalStateException {
    public IllegalTransitionException(PaymentState from, PaymentState to) {
        super("Payment cannot move from " + from + " to " + to);
    }
}
