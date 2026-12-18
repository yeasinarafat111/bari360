package com.southpawn.bari360.payment;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.notify.Notifier;
import com.southpawn.bari360.auth.*;
import com.southpawn.bari360.technician.*;
import java.math.BigDecimal;
import java.time.Duration;
import java.time.Instant;
import java.util.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.transaction.annotation.Transactional;

/** Every payment transition, the hourly hold job, disputes and payouts, against the real services and an in-memory database. */
@SpringBootTest
@Transactional
@TestPropertySource(properties = "BARI360_UPLOAD_DIR=target/test-uploads")
class PaymentFlowTest {
    static final Actor ADMIN = new Actor(9000L, "ADMIN");

    @Autowired PaymentService payments;
    @Autowired DisputeService disputes;
    @Autowired JobWorkflowService workflow;
    @Autowired EvidenceFileRepository evidenceFiles;
    @Autowired HoldReleaseScheduler scheduler;
    @Autowired PaymentRepository paymentRepo;
    @Autowired PaymentEventRepository eventRepo;
    @Autowired JobRepository jobs;
    @Autowired UserRepository users;
    @Autowired TechnicianRepository technicians;
    @Autowired DisputeRepository disputeRepo;
    @Autowired TrainingRecordRepository trainingRepo;
    @Autowired DisputePhotoRepository photoRepo;
    @MockitoBean Notifier sms;

    User customer, techUser, inspector;
    Technician tech;
    int seq = 0;

    @BeforeEach
    void setUp() {
        when(sms.notify(anyString(), anyString())).thenReturn(true);
        customer = user("Customer", Role.TENANT);
        techUser = user("Tariq", Role.TECHNICIAN);
        inspector = user("Ina", Role.INSPECTOR);
        tech = technician(techUser, "AC", 4.0);
    }

    User user(String name, Role role) {
        User u = new User();
        u.setPhone("88019" + String.format("%08d", System.nanoTime() % 100_000_000L + (seq++)));
        u.setName(name);
        u.setRole(role);
        return users.save(u);
    }

    Technician technician(User u, String trade, double rating) {
        Technician t = new Technician();
        t.setUserId(u.getId());
        t.setTrade(trade);
        t.setRating(rating);
        t.setVerificationStatus(VerificationStatus.VERIFIED);
        return technicians.save(t);
    }

    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};

    static List<MockMultipartFile> png() {
        return List.of(new MockMultipartFile("photos", "p.png", "image/png", PNG));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    static List<org.springframework.web.multipart.MultipartFile> files() {
        return (List) png();
    }

    /** Requested, quoted 2000 taka and accepted by the customer: a payment waiting for money (made by PaymentJobEventListener). */
    Payment acceptedJobPayment() {
        return acceptedJobPayment(tech, techUser, "2000");
    }

    Payment acceptedJobPayment(Technician t, User tu, String price) {
        Job job = workflow.requestJob(customer.getId(), t.getId(), "AC is not cooling");
        workflow.quote(tu.getId(), job.getId(), null, new BigDecimal(price));
        workflow.acceptQuote(customer.getId(), job.getId());
        return paymentRepo.findByJobIdOrderByIdAsc(job.getId()).get(0);
    }

    Payment confirmed(Payment p) {
        assertEquals(PaymentService.Outcome.DONE, payments.submitReference(customer.getId(), p.getId(), PayoutMethod.BKASH, "TX" + p.getId() + "ABC"));
        assertEquals(PaymentService.Outcome.DONE, payments.confirm(ADMIN, p.getId()));
        return paymentRepo.findById(p.getId()).orElseThrow();
    }

    /** Drives a job through start, finish and close with the real workflow, so the close event starts the hold. */
    void finishAndClose(Job job, User tu) {
        Job j = jobs.findById(job.getId()).orElseThrow();
        workflow.startJob(tu.getId(), j.getId(), j.getStartCode(), files());
        workflow.completeJob(tu.getId(), j.getId(), jobs.findById(j.getId()).orElseThrow().getFinishCode(), files(), files());
        workflow.closeJob(customer.getId(), j.getId());
    }

    Payment heldAndClosed() {
        Payment p = confirmed(acceptedJobPayment());
        finishAndClose(jobs.findById(p.getJobId()).orElseThrow(), techUser);
        return paymentRepo.findById(p.getId()).orElseThrow();
    }

    Payment disputed() {
        Payment p = heldAndClosed();
        assertEquals(DisputeService.Outcome.DONE, disputes.open(customer.getId(), p.getId(), "Still not cooling", null));
        return paymentRepo.findById(p.getId()).orElseThrow();
    }

    Dispute assignedDispute() {
        Payment p = disputed();
        Dispute d = disputeRepo.findFirstByPaymentIdOrderByIdDesc(p.getId()).orElseThrow();
        assertEquals(DisputeService.Outcome.DONE, disputes.assign(ADMIN, d.getId(), inspector.getId()));
        return d;
    }

    DisputeService.VerdictCommand verdict(Verdict v, Remedy r) {
        Map<String, Boolean> answers = new HashMap<>();
        Map<String, String> readings = new HashMap<>();
        for (var item : ChecklistCatalog.forTrade("AC")) {
            answers.put(item.key(), v == Verdict.TECHNICIAN_RIGHT);
            if (item.readingRequired()) readings.put(item.key(), "55 psi at 28 C");
        }
        return new DisputeService.VerdictCommand(v, r, "Visited the flat", answers, readings);
    }

    List<PaymentEvent> events(Payment p) {
        return eventRepo.findByPaymentIdOrderByIdAsc(p.getId());
    }

    // ---- creation, reference, confirmation ----

    @Test
    void acceptingAJobCreatesAPaymentAwaitingMoney() {
        Payment p = acceptedJobPayment();
        assertEquals(PaymentState.AWAITING_PAYMENT, p.getState());
        assertEquals(new BigDecimal("2000.00"), p.getAmount());
        assertEquals(PaymentKind.JOB, p.getKind());
        var first = events(p).get(0);
        assertNull(first.getFromState());
        assertEquals(PaymentState.AWAITING_PAYMENT, first.getToState());
        assertEquals("CUSTOMER", first.getActorLabel(), "the customer accepting the quote creates the payment");
        assertTrue(first.getNote().contains("BDT 2,000"));
    }

    @Test
    void customerReferenceIsValidatedAndNotReused() {
        Payment p = acceptedJobPayment();
        assertEquals(PaymentService.Outcome.NOT_FOUND, payments.submitReference(customer.getId() + 1, p.getId(), PayoutMethod.BANK, "TX12345"));
        assertEquals(PaymentService.Outcome.BAD_INPUT, payments.submitReference(customer.getId(), p.getId(), PayoutMethod.BANK, "x"));
        assertEquals(PaymentService.Outcome.BAD_INPUT, payments.submitReference(customer.getId(), p.getId(), null, "TX12345"));
        assertEquals(PaymentService.Outcome.DONE, payments.submitReference(customer.getId(), p.getId(), PayoutMethod.BANK, "TX12345"));

        Payment second = confirmedSecondPayment();
        assertEquals(PaymentService.Outcome.DUPLICATE, payments.submitReference(customer.getId(), second.getId(), PayoutMethod.BANK, "tx12345"));
        assertEquals(PaymentService.Outcome.DONE, payments.submitReference(customer.getId(), second.getId(), PayoutMethod.BKASH, "tx12345"), "same text on another method is fine");
    }

    Payment confirmedSecondPayment() {
        return acceptedJobPayment(tech, techUser, "500");
    }

    @Test
    void adminConfirmMovesToPaidHeldWritesTheAuditAndTextsBothSides() {
        Payment p = acceptedJobPayment();
        assertEquals(PaymentService.Outcome.BAD_INPUT, payments.confirm(ADMIN, p.getId()), "needs a reference first");
        payments.submitReference(customer.getId(), p.getId(), PayoutMethod.BKASH, "TX99887766");
        assertEquals(PaymentService.Outcome.BAD_INPUT, payments.confirm(new Actor(5L, "TENANT"), p.getId()), "only admin confirms");

        assertEquals(PaymentService.Outcome.DONE, payments.confirm(ADMIN, p.getId()));
        Payment held = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals(PaymentState.PAID_HELD, held.getState());
        assertNotNull(held.getPaidAt());
        assertNull(held.getHoldUntil(), "the hold clock starts when the job is closed");

        PaymentEvent e = events(held).get(events(held).size() - 1);
        assertEquals(PaymentState.AWAITING_PAYMENT, e.getFromState());
        assertEquals(PaymentState.PAID_HELD, e.getToState());
        assertEquals("ADMIN", e.getActorLabel());
        assertNotNull(e.getAt());
        assertNotNull(e.getNote());

        verify(sms).notify(eq(customer.getPhone()), contains("got your payment of BDT 2,000"));
        verify(sms).notify(eq(techUser.getPhone()), contains("Start work."));
        assertEquals(PaymentService.Outcome.NOT_ALLOWED, payments.confirm(ADMIN, p.getId()), "cannot confirm twice");
    }

    @Test
    void rejectingAReferenceClearsItAndAsksAgain() {
        Payment p = acceptedJobPayment();
        assertEquals(PaymentService.Outcome.NOT_ALLOWED, payments.rejectReference(ADMIN, p.getId()), "nothing to reject yet");
        payments.submitReference(customer.getId(), p.getId(), PayoutMethod.BANK, "WRONG1234");
        assertEquals(PaymentService.Outcome.DONE, payments.rejectReference(ADMIN, p.getId()));
        Payment after = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals(PaymentState.AWAITING_PAYMENT, after.getState());
        assertNull(after.getCustomerReference());
        verify(sms).notify(eq(customer.getPhone()), contains("could not match"));
    }

    // ---- hold and the hourly job ----

    @Test
    void closingTheJobSetsHoldUntilThreeDaysLater() {
        Payment p = heldAndClosed();
        Job job = jobs.findById(p.getJobId()).orElseThrow();
        assertEquals(JobStatus.CLOSED, job.getStatus());
        assertEquals(job.getClosedAt().plus(Duration.ofDays(3)), p.getHoldUntil());
        assertEquals(PaymentState.PAID_HELD, p.getState());
    }

    @Test
    void hourlyJobReleasesOnlyPastHoldPaymentsWithoutADispute() {
        Payment due = heldAndClosed();
        due.setHoldUntil(Instant.now().minusSeconds(60));
        paymentRepo.save(due);
        assertEquals(PaymentState.PAID_HELD, due.getState());

        // a second held payment still inside its hold
        Payment second = acceptedJobPayment(tech, techUser, "700");
        Payment notDue = confirmed(second);
        finishAndClose(jobs.findById(second.getJobId()).orElseThrow(), techUser);

        scheduler.run();

        assertEquals(PaymentState.RELEASE_DUE, paymentRepo.findById(due.getId()).orElseThrow().getState());
        assertNotNull(paymentRepo.findById(due.getId()).orElseThrow().getReleaseDueAt());
        assertEquals(PaymentState.PAID_HELD, paymentRepo.findById(notDue.getId()).orElseThrow().getState());
        PaymentEvent e = events(due).get(events(due).size() - 1);
        assertEquals("SYSTEM", e.getActorLabel());
        assertNull(e.getActorId());
        assertEquals(PaymentState.PAID_HELD, e.getFromState());
        assertEquals(0, payments.releaseOverdueHolds(), "a second run changes nothing");
    }

    @Test
    void hourlyJobSkipsAPaymentThatHasAnOpenDispute() {
        Payment p = disputed();
        p.setHoldUntil(Instant.now().minusSeconds(60));
        p.setState(PaymentState.PAID_HELD); // simulate a stale state next to an open dispute
        paymentRepo.save(p);
        assertEquals(0, payments.releaseOverdueHolds());
        assertEquals(PaymentState.PAID_HELD, paymentRepo.findById(p.getId()).orElseThrow().getState());
    }

    // ---- disputes ----

    @Test
    void customerCanDisputeOnlyInsideTheWindowOnTheirOwnHeldPayment() {
        Payment p = heldAndClosed();
        assertEquals(DisputeService.Outcome.NOT_FOUND, disputes.open(customer.getId() + 99, p.getId(), "x", null));
        assertEquals(DisputeService.Outcome.BAD_INPUT, disputes.open(customer.getId(), p.getId(), "  ", null));

        p.setHoldUntil(Instant.now().minusSeconds(1));
        paymentRepo.save(p);
        assertEquals(DisputeService.Outcome.NOT_ALLOWED, disputes.open(customer.getId(), p.getId(), "Too late", null));

        p.setHoldUntil(Instant.now().plusSeconds(3600));
        paymentRepo.save(p);
        assertEquals(DisputeService.Outcome.DONE, disputes.open(customer.getId(), p.getId(), "Still not cooling", null));
        Payment after = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals(PaymentState.DISPUTED, after.getState());
        assertEquals(DisputeService.Outcome.NOT_ALLOWED, disputes.open(customer.getId(), p.getId(), "Again", null));
        verify(sms).notify(eq(customer.getPhone()), contains("dispute is open"));
        verify(sms).notify(eq(techUser.getPhone()), contains("opened a dispute"));
        assertEquals("CUSTOMER", events(after).get(events(after).size() - 1).getActorLabel());
    }

    @Test
    void aDisputeKeepsItsPhotosAndRefusesFakeImages() {
        Payment p = heldAndClosed();
        var fake = new MockMultipartFile("photos", "a.png", "image/png", "not an image".getBytes());
        assertThrows(IllegalArgumentException.class, () -> disputes.open(customer.getId(), p.getId(), "Bad", List.of(fake)));
        assertEquals(0, evidenceFiles.findByJobIdAndKind(p.getJobId(), EvidenceKind.DISPUTE).size());
        assertEquals(PaymentState.PAID_HELD, paymentRepo.findById(p.getId()).orElseThrow().getState());

        assertEquals(DisputeService.Outcome.DONE, disputes.open(customer.getId(), p.getId(), "Bad", files()));
        Dispute d = disputeRepo.findFirstByPaymentIdOrderByIdDesc(p.getId()).orElseThrow();
        assertEquals(1, photoRepo.countByDisputeId(d.getId()));
        assertEquals(1, evidenceFiles.findByJobIdAndKind(p.getJobId(), EvidenceKind.DISPUTE).size());
    }

    @Test
    void onlyAnInspectorCanBeAssignedAndOnlyThatInspectorDecides() {
        Payment p = disputed();
        Dispute d = disputeRepo.findFirstByPaymentIdOrderByIdDesc(p.getId()).orElseThrow();
        assertEquals(DisputeService.Outcome.BAD_INPUT, disputes.assign(ADMIN, d.getId(), customer.getId()));
        assertEquals(DisputeService.Outcome.BAD_INPUT, disputes.assign(ADMIN, d.getId(), null));
        assertEquals(DisputeService.Outcome.NOT_FOUND, disputes.assign(ADMIN, 999999L, inspector.getId()));
        assertEquals(DisputeService.Outcome.NOT_FOUND, disputes.recordVerdict(inspector.getId(), d.getId(), verdict(Verdict.TECHNICIAN_RIGHT, null), null), "not assigned yet");

        assertEquals(DisputeService.Outcome.DONE, disputes.assign(ADMIN, d.getId(), inspector.getId()));
        assertEquals(DisputeStatus.ASSIGNED, disputeRepo.findById(d.getId()).orElseThrow().getStatus());
        verify(sms).notify(eq(inspector.getPhone()), contains("dispute assigned to you"));
        verify(sms).notify(eq(customer.getPhone()), contains("inspector was assigned"));
        verify(sms).notify(eq(techUser.getPhone()), contains("inspector was assigned"));

        User other = user("Other inspector", Role.INSPECTOR);
        assertEquals(DisputeService.Outcome.NOT_FOUND, disputes.recordVerdict(other.getId(), d.getId(), verdict(Verdict.TECHNICIAN_RIGHT, null), null));
    }

    @Test
    void theChecklistMustBeCompleteWithReadings() {
        Dispute d = assignedDispute();
        var full = verdict(Verdict.TECHNICIAN_RIGHT, null);
        var noGauge = new DisputeService.VerdictCommand(full.verdict(), null, "x", full.answers(), Map.of());
        assertEquals(DisputeService.Outcome.BAD_INPUT, disputes.recordVerdict(inspector.getId(), d.getId(), noGauge, null));
        var missingAnswer = new DisputeService.VerdictCommand(full.verdict(), null, "x", Map.of("guideline", true), full.readings());
        assertEquals(DisputeService.Outcome.BAD_INPUT, disputes.recordVerdict(inspector.getId(), d.getId(), missingAnswer, null));
        var wrongNoRemedy = verdict(Verdict.TECHNICIAN_WRONG, null);
        assertEquals(DisputeService.Outcome.BAD_INPUT, disputes.recordVerdict(inspector.getId(), d.getId(), wrongNoRemedy, null));
        assertEquals(DisputeStatus.ASSIGNED, disputeRepo.findById(d.getId()).orElseThrow().getStatus(), "nothing changed");
    }

    @Test
    void technicianRightMovesToReleaseDue() {
        Dispute d = assignedDispute();
        assertEquals(DisputeService.Outcome.DONE, disputes.recordVerdict(inspector.getId(), d.getId(), verdict(Verdict.TECHNICIAN_RIGHT, null), null));
        Payment p = paymentRepo.findById(d.getPaymentId()).orElseThrow();
        assertEquals(PaymentState.RELEASE_DUE, p.getState());
        assertEquals(DisputeStatus.RESOLVED, disputeRepo.findById(d.getId()).orElseThrow().getStatus());
        assertEquals(0, technicians.findById(tech.getId()).orElseThrow().getDisputeLosses());
        assertEquals(PaymentState.DISPUTED, events(p).get(events(p).size() - 1).getFromState());
        assertEquals("INSPECTOR", events(p).get(events(p).size() - 1).getActorLabel());
        verify(sms).notify(eq(customer.getPhone()), contains("done correctly"));
        verify(sms).notify(eq(techUser.getPhone()), contains("Payout of BDT 2,000"));
    }

    @Test
    void technicianWrongWithRefundRecordsARefundAStrikeAndTraining() {
        Dispute d = assignedDispute();
        assertEquals(DisputeService.Outcome.DONE, disputes.recordVerdict(inspector.getId(), d.getId(), verdict(Verdict.TECHNICIAN_WRONG, Remedy.REFUND), null));
        Payment p = paymentRepo.findById(d.getPaymentId()).orElseThrow();
        assertEquals(PaymentState.REFUNDED, p.getState());
        assertNull(p.getRefundReference(), "the transfer is recorded later by admin");
        assertEquals(1, technicians.findById(tech.getId()).orElseThrow().getDisputeLosses());
        var records = trainingRepo.findByTechnicianIdOrderByTrainingDateDesc(tech.getId());
        assertEquals(1, records.size());
        assertTrue(records.get(0).getNotes().startsWith("MANDATORY"));
        assertEquals(1, payments.refundsDue().size());
        verify(sms).notify(eq(customer.getPhone()), contains("will refund BDT 2,000"));
        verify(sms).notify(eq(techUser.getPhone()), contains("strike and a training task"));

        assertEquals(PaymentService.Outcome.BAD_INPUT, payments.recordRefund(ADMIN, p.getId(), "x"));
        assertEquals(PaymentService.Outcome.DONE, payments.recordRefund(ADMIN, p.getId(), "REFUND-5566"));
        Payment done = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals("REFUND-5566", done.getRefundReference());
        assertEquals(PaymentState.REFUNDED, done.getState());
        assertTrue(payments.refundsDue().isEmpty());
        assertEquals(PaymentService.Outcome.NOT_ALLOWED, payments.recordRefund(ADMIN, p.getId(), "REFUND-5566"));
        verify(sms).notify(eq(customer.getPhone()), contains("sent your refund of BDT 2,000"));
    }

    @Test
    void technicianWrongWithRedoOrdersAFreeJobWithAnotherVerifiedTechnicianThenReleases() {
        User otherUser = user("Other tech", Role.TECHNICIAN);
        Technician other = technician(otherUser, "AC", 5.0);
        Dispute d = assignedDispute();
        assertEquals(DisputeService.Outcome.DONE, disputes.recordVerdict(inspector.getId(), d.getId(), verdict(Verdict.TECHNICIAN_WRONG, Remedy.REDO), null));

        Payment p = paymentRepo.findById(d.getPaymentId()).orElseThrow();
        assertEquals(PaymentState.REDO_ORDERED, p.getState());
        Dispute resolved = disputeRepo.findById(d.getId()).orElseThrow();
        Job redo = jobs.findById(resolved.getRedoJobId()).orElseThrow();
        assertEquals(JobStatus.ACCEPTED, redo.getStatus());
        assertEquals(p.getJobId(), redo.getRedoOfJobId());
        assertNotEquals(tech.getId(), redo.getTechnicianId());
        assertEquals(redo.getTechnicianId(), p.getTechnicianId(), "the payee follows the redo");
        assertNull(redo.getPrice(), "a redo is free for the customer");
        assertEquals(1, technicians.findById(tech.getId()).orElseThrow().getDisputeLosses());
        assertEquals(1, trainingRepo.findByTechnicianIdOrderByTrainingDateDesc(tech.getId()).size());
        assertTrue(jobs.findById(p.getJobId()).orElseThrow().isRedo() && jobs.findById(p.getJobId()).orElseThrow().isDisputeLost());
        assertTrue(payments.releaseOverdueHolds() == 0);

        // the redo technician does the work, the customer closes it, and the held money is released to them
        User redoUser = users.findById(technicians.findById(redo.getTechnicianId()).orElseThrow().getUserId()).orElseThrow();
        assertNotNull(redo.getStartCode(), "the customer gives this code to the redo technician");
        finishAndClose(redo, redoUser);
        Payment released = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals(PaymentState.RELEASE_DUE, released.getState());
        assertNotNull(released.getReleaseDueAt());
        assertNotEquals(0L, other.getId());
        verify(sms).notify(eq(customer.getPhone()), contains("will redo it free"));
    }

    @Test
    void redoNeedsAnotherVerifiedTechnicianInTheTrade() {
        tech.setTrade("Gadget");
        tech.setTrades("Gadget");
        technicians.save(tech);
        Payment p = confirmed(acceptedJobPayment());
        finishAndClose(jobs.findById(p.getJobId()).orElseThrow(), techUser);
        disputes.open(customer.getId(), p.getId(), "Broken", null);
        Dispute d = disputeRepo.findFirstByPaymentIdOrderByIdDesc(p.getId()).orElseThrow();
        disputes.assign(ADMIN, d.getId(), inspector.getId());

        assertEquals(DisputeService.Outcome.NO_REDO_TECHNICIAN, disputes.recordVerdict(inspector.getId(), d.getId(), verdict(Verdict.TECHNICIAN_WRONG, Remedy.REDO), null));
        assertEquals(PaymentState.DISPUTED, paymentRepo.findById(p.getId()).orElseThrow().getState());
        assertEquals(0, technicians.findById(tech.getId()).orElseThrow().getDisputeLosses(), "nothing was changed");
    }

    // ---- payouts ----

    Payment releaseDue() {
        Payment p = heldAndClosed();
        p.setHoldUntil(Instant.now().minusSeconds(5));
        paymentRepo.save(p);
        payments.releaseOverdueHolds();
        Payment due = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals(PaymentState.RELEASE_DUE, due.getState());
        return due;
    }

    @Test
    void payoutListShowsFullDetailsAndTheCommissionSplit() {
        Payment p = releaseDue();
        var before = payments.payoutsDue();
        assertEquals(1, before.size());
        assertFalse(before.get(0).hasDetails());
        assertEquals("BDT 2,000", before.get(0).amount());
        assertEquals("10%", before.get(0).percent());
        assertEquals("BDT 200", before.get(0).commission());
        assertEquals("BDT 1,800", before.get(0).net());

        tech.setPayoutMethod(PayoutMethod.BKASH);
        tech.setPayoutAccount("8801700000042");
        technicians.save(tech);
        assertEquals("8801700000042", payments.payoutsDue().get(0).account(), "admin sees the full number");
        assertEquals(p.getId(), payments.payoutsDue().get(0).paymentId());
    }

    @Test
    void recordingAPayoutReleasesTheMoneyAndTextsTheTechnician() {
        Payment p = releaseDue();
        assertEquals(PaymentService.Outcome.NO_PAYOUT_DETAILS, payments.recordPayout(ADMIN, p.getId(), "TRX-778899"));
        tech.setPayoutMethod(PayoutMethod.BANK);
        tech.setPayoutBankName("City Bank");
        tech.setPayoutAccount("1234567890");
        technicians.save(tech);
        assertEquals(PaymentService.Outcome.BAD_INPUT, payments.recordPayout(ADMIN, p.getId(), "!"));
        assertEquals(PaymentService.Outcome.DONE, payments.recordPayout(ADMIN, p.getId(), "TRX-778899"));

        Payment done = paymentRepo.findById(p.getId()).orElseThrow();
        assertEquals(PaymentState.RELEASED, done.getState());
        assertEquals(new BigDecimal("200.00"), done.getCommissionAmount());
        assertEquals(new BigDecimal("1800.00"), done.getNetAmount());
        assertEquals("TRX-778899", done.getPayoutReference());
        assertNotNull(done.getReleasedAt());
        verify(sms).notify(eq(techUser.getPhone()), contains("payout of BDT 1,800"));
        assertEquals(PaymentService.Outcome.NOT_ALLOWED, payments.recordPayout(ADMIN, p.getId(), "TRX-778899"));
        assertTrue(payments.payoutsDue().isEmpty());
    }

    // ---- extras ----

    @Test
    void anApprovedExtraIsASecondPaymentAndADeclinedOneIsNot() {
        Payment first = acceptedJobPayment();
        var capacitor = workflow.raiseExtraWork(techUser.getId(), first.getJobId(), "New capacitor", new BigDecimal("650"), false, null, null, files());
        var gas = workflow.raiseExtraWork(techUser.getId(), first.getJobId(), "Extra cable", new BigDecimal("300"), false, null, null, files());
        assertEquals(1, paymentRepo.findByJobIdOrderByIdAsc(first.getJobId()).size(), "a proposal is not a payment yet");

        workflow.decideExtraWork(customer.getId(), capacitor.getId(), true);
        workflow.decideExtraWork(customer.getId(), gas.getId(), false);

        var list = paymentRepo.findByJobIdOrderByIdAsc(first.getJobId());
        assertEquals(2, list.size());
        assertEquals(PaymentKind.EXTRA, list.get(1).getKind());
        assertEquals(capacitor.getId(), list.get(1).getExtraId());
        assertEquals(new BigDecimal("650.00"), list.get(1).getAmount());
        assertEquals(PaymentState.AWAITING_PAYMENT, list.get(1).getState());
        assertEquals(new BigDecimal("2000.00"), list.get(0).getAmount(), "the first payment keeps the agreed price");

        // deciding the second extra does not create a duplicate for the first
        assertEquals(2, paymentRepo.findByJobIdOrderByIdAsc(first.getJobId()).size());
    }

    // ---- guards ----

    @Test
    void theLedgerRefusesIllegalMovesAndWritesNoEvent() {
        Payment p = acceptedJobPayment();
        int before = events(p).size();
        PaymentLedger ledger = new PaymentLedger(paymentRepo, eventRepo, java.time.Clock.systemUTC());
        assertThrows(IllegalTransitionException.class, () -> ledger.move(p, PaymentState.RELEASED, ADMIN, "skip ahead"));
        assertEquals(before, events(p).size());
        assertEquals(PaymentState.AWAITING_PAYMENT, paymentRepo.findById(p.getId()).orElseThrow().getState());
    }
}
