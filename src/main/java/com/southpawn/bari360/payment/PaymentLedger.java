package com.southpawn.bari360.payment;

import java.time.Clock;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * The only place a payment is created or changes state. Checks the state machine and writes one
 * PaymentEvent per change, so the audit trail can never be skipped.
 */
@Component
@Transactional
public class PaymentLedger {

    private final PaymentRepository payments;
    private final PaymentEventRepository events;
    private final Clock clock;

    public PaymentLedger(PaymentRepository payments, PaymentEventRepository events, Clock clock) {
        this.payments = payments;
        this.events = events;
        this.clock = clock;
    }

    /** Saves a new payment in AWAITING_PAYMENT and records its first event. */
    public Payment open(Payment payment, Actor actor, String note) {
        payment.setState(PaymentState.AWAITING_PAYMENT);
        Payment saved = payments.save(payment);
        record(saved, actor, null, PaymentState.AWAITING_PAYMENT, note);
        return saved;
    }

    /** Moves to the next state, or throws IllegalTransitionException. */
    public Payment move(Payment payment, PaymentState to, Actor actor, String note) {
        PaymentState from = payment.getState();
        if (!from.canMoveTo(to)) throw new IllegalTransitionException(from, to);
        payment.setState(to);
        Payment saved = payments.save(payment);
        record(saved, actor, from, to, note);
        return saved;
    }

    /** Records something that happened without a state change (a reference sent, a refund transfer entered). */
    public void note(Payment payment, Actor actor, String note) {
        record(payment, actor, payment.getState(), payment.getState(), note);
    }

    private void record(Payment p, Actor actor, PaymentState from, PaymentState to, String note) {
        PaymentEvent e = new PaymentEvent();
        e.setPaymentId(p.getId());
        e.setActorId(actor.userId());
        e.setActorLabel(actor.label());
        e.setAt(clock.instant());
        e.setFromState(from);
        e.setToState(to);
        e.setNote(note);
        events.save(e);
    }
}
