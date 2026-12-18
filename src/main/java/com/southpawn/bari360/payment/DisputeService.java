package com.southpawn.bari360.payment;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.payment.PaymentViews.*;
import com.southpawn.bari360.technician.*;
import java.time.Clock;
import java.time.Instant;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/** Disputes: the customer opens one within 3 days of close, admin assigns an inspector, the inspector decides. */
@Service
@Transactional
public class DisputeService {

    public static final int MAX_PHOTOS = 5;
    private static final SecureRandom RANDOM = new SecureRandom();

    public enum Outcome { DONE, NOT_FOUND, NOT_ALLOWED, BAD_INPUT, NO_REDO_TECHNICIAN }

    /** What the inspector filled in. answers: checklist key -> passed. readings: checklist key -> text. */
    public record VerdictCommand(Verdict verdict, Remedy remedy, String note, Map<String, Boolean> answers,
                                 Map<String, String> readings) {}

    private final DisputeRepository disputes;
    private final PaymentRepository payments;
    private final PaymentLedger ledger;
    private final InspectionCheckRepository checks;
    private final DisputePhotoRepository photos;
    private final EvidenceFileRepository evidenceFiles;
    private final EvidenceStorage storage;
    private final TrainingRecordRepository training;
    private final JobWorkflowService jobWorkflow;
    private final JobRepository jobs;
    private final TechnicianRepository technicians;
    private final UserRepository users;
    private final PartyDirectory parties;
    private final PaymentNotifier notifier;
    private final Clock clock;

    public DisputeService(DisputeRepository disputes, PaymentRepository payments, PaymentLedger ledger,
                          InspectionCheckRepository checks, DisputePhotoRepository photos,
                          EvidenceFileRepository evidenceFiles, EvidenceStorage storage,
                          TrainingRecordRepository training, JobWorkflowService jobWorkflow,
                          JobRepository jobs, TechnicianRepository technicians,
                          UserRepository users, PartyDirectory parties, PaymentNotifier notifier, Clock clock) {
        this.disputes = disputes;
        this.payments = payments;
        this.ledger = ledger;
        this.checks = checks;
        this.photos = photos;
        this.evidenceFiles = evidenceFiles;
        this.storage = storage;
        this.training = training;
        this.jobWorkflow = jobWorkflow;
        this.jobs = jobs;
        this.technicians = technicians;
        this.users = users;
        this.parties = parties;
        this.notifier = notifier;
        this.clock = clock;
    }

    // ---- customer opens ----

    /** Throws IllegalArgumentException when a photo is not an acceptable image; nothing is saved then. */
    public Outcome open(Long customerId, Long paymentId, String reason, List<MultipartFile> photoFiles) {
        Payment p = payments.findById(paymentId).filter(x -> x.getPayerId().equals(customerId)).orElse(null);
        if (p == null) return Outcome.NOT_FOUND;
        Instant now = clock.instant();
        if (p.getState() != PaymentState.PAID_HELD || p.getHoldUntil() == null || !now.isBefore(p.getHoldUntil())) {
            return Outcome.NOT_ALLOWED;
        }
        String why = reason == null ? "" : reason.trim();
        if (why.isEmpty() || why.length() > 1000) return Outcome.BAD_INPUT;
        List<MultipartFile> files = realFiles(photoFiles);

        Dispute d = new Dispute();
        d.setPaymentId(p.getId());
        d.setJobId(p.getJobId());
        d.setOpenedBy(customerId);
        d.setReason(why);
        d.setOpenedAt(now);
        disputes.save(d);
        attach(d, files, EvidenceKind.DISPUTE, DisputePhoto.Source.CUSTOMER, customerId);
        ledger.move(p, PaymentState.DISPUTED, new Actor(customerId, "CUSTOMER"), "Dispute opened");
        parties.forPayment(p).ifPresent(notifier::disputeOpened);
        return Outcome.DONE;
    }

    // ---- admin assigns ----

    public Outcome assign(Actor admin, Long disputeId, Long inspectorUserId) {
        Dispute d = disputes.findById(disputeId).orElse(null);
        if (d == null) return Outcome.NOT_FOUND;
        if (d.getStatus() == DisputeStatus.RESOLVED) return Outcome.NOT_ALLOWED;
        User inspector = inspectorUserId == null ? null : users.findById(inspectorUserId).orElse(null);
        if (inspector == null || inspector.getRole() != Role.INSPECTOR) return Outcome.BAD_INPUT;
        d.setInspectorId(inspector.getId());
        d.setStatus(DisputeStatus.ASSIGNED);
        d.setAssignedAt(clock.instant());
        disputes.save(d);
        payments.findById(d.getPaymentId()).ifPresent(p -> {
            ledger.note(p, admin, "Inspector assigned to the dispute");
            parties.forPayment(p).ifPresent(pp -> notifier.inspectorAssigned(pp, inspector.getPhone()));
        });
        return Outcome.DONE;
    }

    // ---- inspector decides ----

    public Outcome recordVerdict(Long inspectorId, Long disputeId, VerdictCommand cmd, List<MultipartFile> photoFiles) {
        Dispute d = disputes.findById(disputeId).filter(x -> inspectorId.equals(x.getInspectorId())).orElse(null);
        if (d == null) return Outcome.NOT_FOUND;
        if (d.getStatus() != DisputeStatus.ASSIGNED) return Outcome.NOT_ALLOWED;
        Payment p = payments.findById(d.getPaymentId()).orElse(null);
        if (p == null || p.getState() != PaymentState.DISPUTED) return Outcome.NOT_ALLOWED;
        Technician original = technicians.findById(p.getTechnicianId()).orElse(null);
        if (original == null || cmd.verdict() == null) return Outcome.BAD_INPUT;
        String note = cmd.note() == null ? "" : cmd.note().trim();
        if (note.length() > 1000) return Outcome.BAD_INPUT;
        if (cmd.verdict() == Verdict.TECHNICIAN_WRONG && cmd.remedy() == null) return Outcome.BAD_INPUT;

        List<ChecklistCatalog.Item> items = ChecklistCatalog.forTrade(original.getTrade());
        List<InspectionCheck> rows = new ArrayList<>();
        for (ChecklistCatalog.Item item : items) {
            Boolean passed = cmd.answers() == null ? null : cmd.answers().get(item.key());
            String reading = cmd.readings() == null ? null : cmd.readings().get(item.key());
            if (passed == null || (item.readingRequired() && (reading == null || reading.isBlank()))) return Outcome.BAD_INPUT;
            InspectionCheck c = new InspectionCheck();
            c.setDisputeId(d.getId());
            c.setItemKey(item.key());
            c.setLabel(item.label());
            c.setPassed(passed);
            c.setReading(reading == null || reading.isBlank() ? null : trim(reading.trim(), 120));
            rows.add(c);
        }

        List<MultipartFile> files = realFiles(photoFiles);
        Technician redoTech = null;
        if (cmd.verdict() == Verdict.TECHNICIAN_WRONG && cmd.remedy() == Remedy.REDO) {
            redoTech = pickRedoTechnician(original);
            if (redoTech == null) return Outcome.NO_REDO_TECHNICIAN;
        }

        checks.saveAll(rows);
        attach(d, files, EvidenceKind.INSPECTION, DisputePhoto.Source.INSPECTOR, inspectorId);

        Instant now = clock.instant();
        Actor actor = new Actor(inspectorId, "INSPECTOR");
        d.setVerdict(cmd.verdict());
        d.setVerdictNote(note.isEmpty() ? null : note);
        d.setStatus(DisputeStatus.RESOLVED);
        d.setResolvedAt(now);
        JobParties before = parties.forPayment(p).orElse(null);

        if (cmd.verdict() == Verdict.TECHNICIAN_RIGHT) {
            p.setReleaseDueAt(now);
            ledger.move(p, PaymentState.RELEASE_DUE, actor, "Inspector found the technician was right");
            if (before != null) notifier.verdictRight(before, p.getAmount());
        } else {
            d.setRemedy(cmd.remedy());
            strikeAndTrain(original, d, inspectorId, cmd.remedy() == Remedy.REDO);
            if (cmd.remedy() == Remedy.REFUND) {
                ledger.move(p, PaymentState.REFUNDED, actor, "Inspector found the technician was wrong: refund");
                if (before != null) notifier.verdictRefund(before, p.getAmount());
            } else {
                Job redo = createRedoJob(p, redoTech);
                d.setRedoJobId(redo.getId());
                p.setTechnicianId(redoTech.getId());
                ledger.move(p, PaymentState.REDO_ORDERED, actor, "Inspector found the technician was wrong: free redo");
                if (before != null) {
                    parties.forJob(redo).ifPresent(r -> notifier.verdictRedo(before, r));
                }
            }
        }
        disputes.save(d);
        return Outcome.DONE;
    }

    /** Another verified technician in the same trade: fewest lost disputes first, then best trust score. */
    private Technician pickRedoTechnician(Technician original) {
        return technicians.findAll().stream()
                .filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .filter(t -> !t.getId().equals(original.getId()))
                .filter(t -> t.offersTrade(original.getTrade()))
                .min(Comparator.comparingInt(Technician::getDisputeLosses)
                        .thenComparing(Comparator.comparingDouble(Technician::getTrustScore).reversed()))
                .orElse(null);
    }

    private Job createRedoJob(Payment p, Technician redoTech) {
        Job original = jobs.findById(p.getJobId()).orElseThrow();
        Job redo = new Job();
        redo.setRequesterId(original.getRequesterId());
        redo.setTechnicianId(redoTech.getId());
        redo.setStatus(JobStatus.ACCEPTED);
        redo.setRedoOfJobId(original.getId());
        redo.setStartCode(String.format("%04d", 1000 + RANDOM.nextInt(9000)));
        redo.setDescription(trim("Free redo of job #" + original.getId() + ": " + original.getDescription(), 1000));
        return jobs.save(redo);
    }

    /** The technician lost: the job counts as a lost dispute (a strike in the trust score) and training is recorded. */
    private void strikeAndTrain(Technician t, Dispute d, Long inspectorId, boolean redo) {
        jobs.findById(d.getJobId()).ifPresent(j -> {
            j.setDisputeLost(true);
            if (redo) j.setRedo(true);
            jobs.save(j);
        });
        jobWorkflow.recomputeTechnicianTrust(t.getId());
        TrainingRecord r = new TrainingRecord();
        r.setTechnicianId(t.getId());
        r.setTrainingDate(LocalDate.now(clock.getZone()));
        r.setTopic("Corrective training: " + t.getTrade() + " work standards and manufacturer guidelines");
        r.setInspectorUserId(inspectorId);
        r.setInspectorName(users.findById(inspectorId).map(u -> u.getName() != null ? u.getName() : "Inspector").orElse("Inspector"));
        r.setNotes("MANDATORY: required after dispute #" + d.getId() + " on job #" + d.getJobId() + ". Complete it before taking new jobs.");
        training.save(r);
    }

    private List<MultipartFile> realFiles(List<MultipartFile> files) {
        List<MultipartFile> real = files == null ? List.of() : files.stream().filter(f -> f != null && !f.isEmpty()).toList();
        if (real.size() > MAX_PHOTOS) throw new IllegalArgumentException("Add at most " + MAX_PHOTOS + " photos.");
        return real;
    }

    /** Stores every photo or none: a bad file removes the ones already written. Throws IllegalArgumentException. */
    private void attach(Dispute d, List<MultipartFile> files, EvidenceKind kind, DisputePhoto.Source source, Long by) {
        List<EvidenceStorage.StoredFile> written = new ArrayList<>();
        try {
            for (MultipartFile f : files) written.add(storage.store(f));
        } catch (RuntimeException e) {
            written.forEach(w -> storage.deleteQuietly(w.storageKey()));
            throw e;
        }
        for (EvidenceStorage.StoredFile w : written) {
            EvidenceFile ef = new EvidenceFile();
            ef.setStorageKey(w.storageKey());
            ef.setContentType(w.contentType());
            ef.setOwnerUserId(by);
            ef.setJobId(d.getJobId());
            ef.setKind(kind);
            ef = evidenceFiles.save(ef);
            DisputePhoto link = new DisputePhoto();
            link.setDisputeId(d.getId());
            link.setEvidenceFileId(ef.getId());
            link.setSource(source);
            photos.save(link);
        }
    }

    // ---- reading ----

    @Transactional(readOnly = true)
    public List<DisputeRow> openDisputes() {
        return disputes.findByStatusInOrderByIdAsc(List.of(DisputeStatus.OPEN, DisputeStatus.ASSIGNED)).stream()
                .map(this::row).flatMap(Optional::stream).toList();
    }

    @Transactional(readOnly = true)
    public List<DisputeRow> assignedTo(Long inspectorId) {
        return disputes.findByInspectorIdAndStatusOrderByIdAsc(inspectorId, DisputeStatus.ASSIGNED).stream()
                .map(this::row).flatMap(Optional::stream).toList();
    }

    @Transactional(readOnly = true)
    public List<InspectorOption> inspectors() {
        return users.findByRole(Role.INSPECTOR).stream()
                .map(u -> new InspectorOption(u.getId(), u.getName() != null ? u.getName() : "Inspector", u.getPhone()))
                .toList();
    }

    /** The checklist form for an assigned inspector, or the finished report for admin. */
    @Transactional(readOnly = true)
    public Optional<InspectionView> inspection(SessionUser viewer, Long disputeId) {
        Dispute d = disputes.findById(disputeId).orElse(null);
        if (d == null) return Optional.empty();
        boolean mine = viewer.role() == Role.INSPECTOR && viewer.id().equals(d.getInspectorId());
        if (!mine && viewer.role() != Role.ADMIN) return Optional.empty();
        Payment p = payments.findById(d.getPaymentId()).orElse(null);
        Optional<JobParties> pp = p == null ? Optional.empty() : parties.forPayment(p);
        if (pp.isEmpty()) return Optional.empty();
        String trade = pp.get().trade();
        Map<String, InspectionCheck> done = new HashMap<>();
        checks.findByDisputeIdOrderByIdAsc(d.getId()).forEach(c -> done.put(c.getItemKey(), c));
        List<CheckRow> rows = ChecklistCatalog.forTrade(trade).stream().map(i -> {
            InspectionCheck c = done.get(i.key());
            return new CheckRow(i.key(), i.label(), i.readingRequired(), c == null ? null : c.isPassed(), c == null ? null : c.getReading());
        }).toList();
        return Optional.of(new InspectionView(d.getId(), d.getJobId(), trade, d.getReason(),
                nameOr(pp.get().customerName(), "Customer"), nameOr(pp.get().technicianName(), "Technician"),
                pp.get().customerPhone(), rows,
                photos.findByDisputeIdAndSourceOrderByIdAsc(d.getId(), DisputePhoto.Source.CUSTOMER).stream().map(DisputePhoto::getEvidenceFileId).toList(),
                photos.findByDisputeIdAndSourceOrderByIdAsc(d.getId(), DisputePhoto.Source.INSPECTOR).stream().map(DisputePhoto::getEvidenceFileId).toList(),
                d.getStatus().name(), d.getVerdict() == null ? null : d.getVerdict().name(), d.getVerdictNote()));
    }

    private Optional<DisputeRow> row(Dispute d) {
        Payment p = payments.findById(d.getPaymentId()).orElse(null);
        if (p == null) return Optional.empty();
        return parties.forPayment(p).map(pp -> {
            String inspector = d.getInspectorId() == null ? null
                    : users.findById(d.getInspectorId()).map(u -> u.getName() != null ? u.getName() : u.getPhone()).orElse(null);
            int strikes = technicians.findById(p.getTechnicianId()).map(Technician::getDisputeLosses).orElse(0);
            return new DisputeRow(d.getId(), d.getJobId(), p.getId(), d.getStatus().name(),
                    nameOr(pp.customerName(), "Customer"), nameOr(pp.technicianName(), "Technician"), pp.trade(),
                    Money.format(p.getAmount()), d.getReason(), inspector, d.getInspectorId(), Dates.dayTime(d.getOpenedAt()),
                    (int) photos.countByDisputeId(d.getId()), strikes);
        });
    }

    private static String nameOr(String name, String fallback) {
        return name == null || name.isBlank() ? fallback : name;
    }

    private static String trim(String s, int max) {
        return s.length() <= max ? s : s.substring(0, max);
    }
}
