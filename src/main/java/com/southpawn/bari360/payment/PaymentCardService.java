package com.southpawn.bari360.payment;

import com.southpawn.bari360.config.PaymentProperties;
import com.southpawn.bari360.payment.PaymentViews.PaymentCard;
import com.southpawn.bari360.payment.PaymentViews.TimelineStep;
import com.southpawn.bari360.technician.Job;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The payment cards on a job page: one per payment, each with its timeline and what the viewer may do. */
@Service
@Transactional(readOnly = true)
public class PaymentCardService {

    private final PaymentRepository payments;
    private final PaymentGateway gateway;
    private final PaymentProperties props;
    private final Clock clock;

    public PaymentCardService(PaymentRepository payments, PaymentGateway gateway, PaymentProperties props, Clock clock) {
        this.payments = payments;
        this.gateway = gateway;
        this.props = props;
        this.clock = clock;
    }

    /** viewerId is the signed-in user; only the person who pays sees the payment form and the dispute button. */
    public List<PaymentCard> cardsFor(Job job, Long viewerId) {
        List<PaymentCard> cards = new ArrayList<>();
        for (Payment p : payments.findByJobIdOrderByIdAsc(job.getId())) cards.add(card(p, viewerId.equals(p.getPayerId())));
        return cards;
    }

    private PaymentCard card(Payment p, boolean viewerPays) {
        Instant now = clock.instant();
        boolean sent = p.referenceSubmitted();
        boolean canPay = viewerPays && p.getState() == PaymentState.AWAITING_PAYMENT && !sent;
        PaymentInstructions how = canPay ? gateway.initiate(p) : null;
        boolean canDispute = viewerPays && p.getState() == PaymentState.PAID_HELD && p.getHoldUntil() != null
                && now.isBefore(p.getHoldUntil());
        return new PaymentCard(p.getId(), p.getKind() == PaymentKind.EXTRA ? "Extra work" : "Job payment",
                Money.format(p.getAmount()), p.getState().name(), steps(p, sent), canPay, sent,
                how == null ? null : how.paymentCode(), how == null ? List.of() : how.channels(),
                props.bankConfigured() || props.bkashConfigured(), canDispute,
                p.getHoldUntil() == null ? null : Dates.dayTime(p.getHoldUntil()));
    }

    /** The timeline both sides see: awaiting payment, paid, held until, then released / disputed / refunded. */
    static List<TimelineStep> steps(Payment p, boolean referenceSent) {
        List<TimelineStep> steps = new ArrayList<>();
        PaymentState st = p.getState();
        if (st == PaymentState.AWAITING_PAYMENT) {
            steps.add(new TimelineStep("Awaiting payment", referenceSent
                    ? "Reference sent. Bari360 is checking it." : "Pay Bari360 " + Money.format(p.getAmount()) + " to start.",
                    TimelineStep.Status.CURRENT));
            steps.add(new TimelineStep("Held safely by Bari360", "Held until the job is closed and 3 days pass.", TimelineStep.Status.UPCOMING));
            steps.add(new TimelineStep("Released to the technician", "After the hold, if there is no dispute.", TimelineStep.Status.UPCOMING));
            return steps;
        }
        steps.add(new TimelineStep("Paid", "Confirmed on " + Dates.day(p.getPaidAt()) + ".", TimelineStep.Status.DONE));
        String held = p.getHoldUntil() == null ? "Held until the job is closed, then 3 days." : "Held until " + Dates.day(p.getHoldUntil()) + ".";
        steps.add(new TimelineStep("Held safely by Bari360", held,
                st == PaymentState.PAID_HELD ? TimelineStep.Status.CURRENT : TimelineStep.Status.DONE));
        switch (st) {
            case PAID_HELD -> steps.add(new TimelineStep("Released to the technician", "After the hold, if there is no dispute.", TimelineStep.Status.UPCOMING));
            case DISPUTED -> steps.add(new TimelineStep("Disputed", "An inspector is deciding. The money stays on hold.", TimelineStep.Status.PROBLEM));
            case RELEASE_DUE -> steps.add(new TimelineStep("Release due", "Bari360 is preparing the technician's payout.", TimelineStep.Status.CURRENT));
            case RELEASED -> steps.add(new TimelineStep("Released", "Paid to the technician on " + Dates.day(p.getReleasedAt()) + ".", TimelineStep.Status.DONE));
            case REFUNDED -> steps.add(new TimelineStep("Refunded", p.getRefundReference() == null
                    ? "The work was found wrong. The refund is being sent." : "Refund sent on " + Dates.day(p.getRefundRecordedAt()) + ".", TimelineStep.Status.PROBLEM));
            case REDO_ORDERED -> steps.add(new TimelineStep("Free redo ordered", "Another verified technician redoes the work. Payment is released when the redo job is closed.", TimelineStep.Status.PROBLEM));
            default -> { }
        }
        return steps;
    }
}
