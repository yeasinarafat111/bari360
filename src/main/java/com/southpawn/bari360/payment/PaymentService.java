package com.southpawn.bari360.payment;

import com.southpawn.bari360.payment.PaymentViews.*;
import com.southpawn.bari360.technician.*;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Payment actions: create, customer reference, admin confirm, hold, release, payout, refund record. */
@Service
@Transactional
public class PaymentService {
    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    /** Money is held this long after the job is closed, and a dispute can be opened in the same window. */
    public static final Duration HOLD = Duration.ofDays(3);

    private static final Pattern REFERENCE = Pattern.compile("[A-Za-z0-9][A-Za-z0-9 _/.-]{3,39}");

    public enum Outcome { DONE, NOT_FOUND, NOT_ALLOWED, BAD_INPUT, DUPLICATE, NO_PAYOUT_DETAILS }

    private final PaymentRepository payments;
    private final PaymentLedger ledger;
    private final PaymentGateway gateway;
    private final PartyDirectory parties;
    private final PaymentNotifier notifier;
    private final CommissionPolicy commission;
    private final JobRepository jobs;
    private final TechnicianRepository technicians;
    private final DisputeRepository disputes;
    private final UserRepository users;
    private final Clock clock;

    public PaymentService(PaymentRepository payments, PaymentLedger ledger, PaymentGateway gateway,
                          PartyDirectory parties, PaymentNotifier notifier, CommissionPolicy commission,
                          JobRepository jobs, TechnicianRepository technicians, DisputeRepository disputes,
                          UserRepository users, Clock clock) {
        this.payments = payments;
        this.ledger = ledger;
        this.gateway = gateway;
        this.parties = parties;
        this.notifier = notifier;
        this.commission = commission;
        this.jobs = jobs;
        this.technicians = technicians;
        this.disputes = disputes;
        this.users = users;
        this.clock = clock;
    }

    // ---- creating payments ----

    /** The job price becomes a payment waiting for money. Calling it again returns the same payment. */
    public Payment createForJob(Job job, Actor actor) {
        return payments.findByJobIdAndKind(job.getId(), PaymentKind.JOB).orElseGet(() -> {
            Payment p = base(job, job.getPrice());
            p.setKind(PaymentKind.JOB);
            return ledger.open(p, actor, "Job accepted at " + Money.format(job.getPrice()));
        });
    }

    /** An approved extra is a second payment for the same job. Calling it again for the same extra changes nothing. */
    public Payment createForExtra(Job job, Long extraId, java.math.BigDecimal amount, Actor actor) {
        return payments.findByExtraId(extraId).orElseGet(() -> {
            Payment p = base(job, amount);
            p.setKind(PaymentKind.EXTRA);
            p.setExtraId(extraId);
            return ledger.open(p, actor, "Extra approved: " + Money.format(amount));
        });
    }

    private Payment base(Job job, java.math.BigDecimal amount) {
        Payment p = new Payment();
        p.setJobId(job.getId());
        p.setAmount(amount);
        p.setPayerId(PartyDirectory.payerOf(job));
        p.setTechnicianId(job.getTechnicianId());
        p.setCreatedAt(clock.instant());
        return p;
    }

    // ---- customer says "I paid" ----

    public Outcome submitReference(Long customerId, Long paymentId, PayoutMethod method, String reference) {
        Payment p = payments.findById(paymentId).filter(x -> x.getPayerId().equals(customerId)).orElse(null);
        if (p == null) return Outcome.NOT_FOUND;
        if (p.getState() != PaymentState.AWAITING_PAYMENT) return Outcome.NOT_ALLOWED;
        String ref = reference == null ? "" : reference.trim();
        if (method == null || !REFERENCE.matcher(ref).matches()) return Outcome.BAD_INPUT;
        if (payments.existsByMethodAndCustomerReferenceIgnoreCaseAndIdNot(method, ref, p.getId())) return Outcome.DUPLICATE;
        p.setMethod(method);
        p.setCustomerReference(ref);
        p.setReferenceSubmittedAt(clock.instant());
        payments.save(p);
        ledger.note(p, new Actor(customerId, "CUSTOMER"), "Customer sent a " + method.label() + " reference");
        return Outcome.DONE;
    }

    // ---- admin checks the money arrived ----

    public Outcome confirm(Actor admin, Long paymentId) {
        Payment p = payments.findById(paymentId).orElse(null);
        if (p == null) return Outcome.NOT_FOUND;
        if (p.getState() != PaymentState.AWAITING_PAYMENT) return Outcome.NOT_ALLOWED;
        Verification v = gateway.verify(p, admin);
        if (!v.confirmed()) return Outcome.BAD_INPUT;
        Instant now = clock.instant();
        p.setPaidAt(now);
        jobs.findById(p.getJobId()).map(Job::getClosedAt).ifPresent(closed -> p.setHoldUntil(closed.plus(HOLD)));
        ledger.move(p, PaymentState.PAID_HELD, admin, v.note());
        parties.forPayment(p).ifPresent(pp -> notifier.paymentConfirmed(pp, p.getAmount()));
        return Outcome.DONE;
    }

    /** The reference does not match the account: clear it so the customer can send the right one. */
    public Outcome rejectReference(Actor admin, Long paymentId) {
        Payment p = payments.findById(paymentId).orElse(null);
        if (p == null) return Outcome.NOT_FOUND;
        if (p.getState() != PaymentState.AWAITING_PAYMENT || !p.referenceSubmitted()) return Outcome.NOT_ALLOWED;
        p.setCustomerReference(null);
        p.setMethod(null);
        p.setReferenceSubmittedAt(null);
        payments.save(p);
        ledger.note(p, admin, "Reference did not match; customer asked to send it again");
        parties.forPayment(p).ifPresent(notifier::referenceRejected);
        return Outcome.DONE;
    }

    // ---- hold ----

    /** The job was closed: start the 3-day hold, and free a payment that was waiting on this redo job. */
    public void onJobClosed(Job job) {
        Instant until = job.getClosedAt().plus(HOLD);
        for (Payment p : payments.findByJobIdOrderByIdAsc(job.getId())) {
            if (p.getState() == PaymentState.PAID_HELD && p.getHoldUntil() == null) {
                p.setHoldUntil(until);
                payments.save(p);
                ledger.note(p, Actor.system(), "Job closed; held until " + Dates.day(until));
            }
        }
        if (job.getRedoOfJobId() != null) {
            payments.findByJobIdOrderByIdAsc(job.getRedoOfJobId()).stream()
                    .filter(p -> p.getState() == PaymentState.REDO_ORDERED).forEach(p -> {
                        p.setReleaseDueAt(clock.instant());
                        ledger.move(p, PaymentState.RELEASE_DUE, Actor.system(), "Redo job closed");
                    });
        }
    }

    /** Hourly: held payments past their hold date, with no open dispute, become RELEASE_DUE. Returns how many. */
    public int releaseOverdueHolds() {
        Instant now = clock.instant();
        int moved = 0;
        for (Payment p : payments.findByStateAndHoldUntilLessThanEqual(PaymentState.PAID_HELD, now)) {
            if (disputes.existsByPaymentIdAndStatusIn(p.getId(), List.of(DisputeStatus.OPEN, DisputeStatus.ASSIGNED))) continue;
            p.setReleaseDueAt(now);
            ledger.move(p, PaymentState.RELEASE_DUE, Actor.system(), "Hold ended with no dispute");
            moved++;
        }
        if (moved > 0) log.info("{} payment(s) moved to release due", moved);
        return moved;
    }

    // ---- payouts and refunds (admin) ----

    public Outcome recordPayout(Actor admin, Long paymentId, String reference) {
        Payment p = payments.findById(paymentId).orElse(null);
        if (p == null) return Outcome.NOT_FOUND;
        if (p.getState() != PaymentState.RELEASE_DUE) return Outcome.NOT_ALLOWED;
        String ref = reference == null ? "" : reference.trim();
        if (!REFERENCE.matcher(ref).matches()) return Outcome.BAD_INPUT;
        Technician t = technicians.findById(p.getTechnicianId()).orElse(null);
        if (t == null || t.getPayoutMethod() == null || blank(t.getPayoutAccount())) return Outcome.NO_PAYOUT_DETAILS;
        var split = commission.split(p.getAmount(), t.getTrade());
        p.setCommissionAmount(split.commission());
        p.setNetAmount(split.net());
        p.setPayoutReference(ref);
        p.setReleasedAt(clock.instant());
        ledger.move(p, PaymentState.RELEASED, admin,
                "Paid " + Money.format(split.net()) + " after " + split.percent().stripTrailingZeros().toPlainString() + "% commission");
        parties.forPayment(p).ifPresent(pp -> notifier.payoutSent(pp, split.net()));
        return Outcome.DONE;
    }

    public Outcome recordRefund(Actor admin, Long paymentId, String reference) {
        Payment p = payments.findById(paymentId).orElse(null);
        if (p == null) return Outcome.NOT_FOUND;
        if (p.getState() != PaymentState.REFUNDED || p.getRefundReference() != null) return Outcome.NOT_ALLOWED;
        String ref = reference == null ? "" : reference.trim();
        if (!REFERENCE.matcher(ref).matches()) return Outcome.BAD_INPUT;
        p.setRefundReference(ref);
        p.setRefundRecordedAt(clock.instant());
        payments.save(p);
        ledger.note(p, admin, "Refund of " + Money.format(p.getAmount()) + " sent to the customer");
        parties.forPayment(p).ifPresent(pp -> notifier.refundSent(pp, p.getAmount()));
        return Outcome.DONE;
    }

    // ---- admin lists ----

    @Transactional(readOnly = true)
    public List<ConfirmRow> toConfirm() {
        List<ConfirmRow> rows = new ArrayList<>();
        for (Payment p : payments.findByStateOrderByIdAsc(PaymentState.AWAITING_PAYMENT)) {
            Optional<JobParties> pp = parties.forPayment(p);
            rows.add(new ConfirmRow(p.getId(), p.getJobId(), p.getKind() == PaymentKind.EXTRA ? "Extra" : "Job",
                    Money.format(p.getAmount()), pp.map(JobParties::customerName).filter(n -> n != null).orElse("Customer"),
                    pp.map(JobParties::trade).orElse(""), p.getMethod() == null ? "" : p.getMethod().label(),
                    p.getCustomerReference(), p.referenceSubmitted(), Dates.dayTime(p.getReferenceSubmittedAt()),
                    ManualPaymentGateway.codeFor(p)));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<PayoutRow> payoutsDue() {
        List<PayoutRow> rows = new ArrayList<>();
        for (Payment p : payments.findByStateOrderByIdAsc(PaymentState.RELEASE_DUE)) {
            Technician t = technicians.findById(p.getTechnicianId()).orElse(null);
            if (t == null) continue;
            var split = commission.split(p.getAmount(), t.getTrade());
            String name = users.findById(t.getUserId()).map(User::getName).filter(n -> n != null).orElse("Technician");
            boolean has = t.getPayoutMethod() != null && !blank(t.getPayoutAccount());
            rows.add(new PayoutRow(p.getId(), p.getJobId(), name, t.getTrade(),
                    has ? t.getPayoutMethod().label() : "", has ? payoutAccountFor(t) : "", has,
                    Money.format(p.getAmount()), split.percent().stripTrailingZeros().toPlainString() + "%",
                    Money.format(split.commission()), Money.format(split.net())));
        }
        return rows;
    }

    @Transactional(readOnly = true)
    public List<RefundRow> refundsDue() {
        List<RefundRow> rows = new ArrayList<>();
        for (Payment p : payments.findByStateOrderByIdAsc(PaymentState.REFUNDED)) {
            if (p.getRefundReference() != null) continue;
            Optional<JobParties> pp = parties.forPayment(p);
            rows.add(new RefundRow(p.getId(), p.getJobId(),
                    pp.map(JobParties::customerName).filter(n -> n != null).orElse("Customer"),
                    pp.map(JobParties::customerPhone).orElse(""), Money.format(p.getAmount()),
                    p.getMethod() == null ? "" : p.getMethod().label(), p.getCustomerReference()));
        }
        return rows;
    }

    /** Full details, for admin only: bank name and number, or the bKash number. */
    private static String payoutAccountFor(Technician t) {
        return t.getPayoutMethod() == PayoutMethod.BANK && !blank(t.getPayoutBankName())
                ? t.getPayoutBankName() + ", " + t.getPayoutAccount() : t.getPayoutAccount();
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
