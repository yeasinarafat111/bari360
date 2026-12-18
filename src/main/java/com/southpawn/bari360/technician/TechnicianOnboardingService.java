package com.southpawn.bari360.technician;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.notify.Notifier;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.util.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Handles technician onboarding (APPLIED -> DOCS_CHECKED -> SKILL_TEST_PASSED -> VERIFIED or REJECTED),
 * reference confirmations, skill test records, and training records.
 */
@Service
@Transactional
public class TechnicianOnboardingService {
    private static final String CODE_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final TechnicianRepository technicians;
    private final TechnicianReferenceRepository references;
    private final SkillTestRecordRepository skillTests;
    private final TrainingRecordRepository trainings;
    private final EvidenceFileRepository evidenceFiles;
    private final UserRepository users;
    private final EvidenceStorage storage;
    private final Notifier notifier;

    public TechnicianOnboardingService(TechnicianRepository technicians,
                                       TechnicianReferenceRepository references,
                                       SkillTestRecordRepository skillTests,
                                       TrainingRecordRepository trainings,
                                       EvidenceFileRepository evidenceFiles,
                                       UserRepository users,
                                       EvidenceStorage storage,
                                       Notifier notifier) {
        this.technicians = technicians;
        this.references = references;
        this.skillTests = skillTests;
        this.trainings = trainings;
        this.evidenceFiles = evidenceFiles;
        this.users = users;
        this.storage = storage;
        this.notifier = notifier;
    }

    public record ApplyCommand(
            List<String> trades,
            String area,
            String nidNumber,
            MultipartFile nidPhoto,
            MultipartFile selfiePhoto,
            MultipartFile certificatePhoto,
            String ref1Name,
            String ref1Phone,
            String ref2Name,
            String ref2Phone) {}

    public Technician apply(Long userId, ApplyCommand cmd) {
        User applicant = users.findById(userId)
                .orElseThrow(() -> new IllegalArgumentException("User not found."));
        List<String> cleanTrades = cmd.trades() == null ? List.of() : cmd.trades().stream()
                .filter(Objects::nonNull).map(String::trim).filter(s -> !s.isBlank()).distinct().toList();
        if (cleanTrades.isEmpty()) throw new IllegalArgumentException("Choose at least one trade.");
        if (blank(cmd.area())) throw new IllegalArgumentException("Enter your service area.");
        String nidDigits = cmd.nidNumber() == null ? "" : cmd.nidNumber().replaceAll("\\D", "");
        if (nidDigits.length() < 10 || nidDigits.length() > 17) {
            throw new IllegalArgumentException("Enter a valid 10 to 17 digit NID number.");
        }
        String phone1 = normalizePhone(cmd.ref1Phone());
        String phone2 = normalizePhone(cmd.ref2Phone());
        if (blank(cmd.ref1Name()) || phone1 == null) {
            throw new IllegalArgumentException("Enter a valid name and BD phone for reference 1.");
        }
        if (blank(cmd.ref2Name()) || phone2 == null) {
            throw new IllegalArgumentException("Enter a valid name and BD phone for reference 2.");
        }
        if (phone1.equals(phone2)) {
            throw new IllegalArgumentException("Please provide two different reference phone numbers.");
        }
        if (phone1.equals(applicant.getPhone()) || phone2.equals(applicant.getPhone())) {
            throw new IllegalArgumentException("References cannot be your own phone number.");
        }

        EvidenceStorage.StoredFile nidStored = storage.store(cmd.nidPhoto());
        EvidenceStorage.StoredFile selfieStored = storage.store(cmd.selfiePhoto());
        EvidenceStorage.StoredFile certStored = (cmd.certificatePhoto() != null && !cmd.certificatePhoto().isEmpty())
                ? storage.store(cmd.certificatePhoto())
                : null;

        Technician tech = technicians.findByUserId(userId).orElseGet(Technician::new);
        if (tech.getId() != null && tech.getVerificationStatus() == VerificationStatus.VERIFIED) {
            throw new IllegalStateException("You are already a verified technician.");
        }
        tech.setUserId(userId);
        tech.setTrade(cleanTrades.get(0));
        tech.setTrades(String.join(", ", cleanTrades));
        tech.setArea(cmd.area().trim());
        tech.setNidNumber(nidDigits);
        tech.setNidLast4(nidDigits.substring(nidDigits.length() - 4));
        tech.setVerificationStatus(VerificationStatus.APPLIED);
        tech.setRejectionReason(null);
        tech.setAppliedAt(Instant.now());
        tech = technicians.save(tech);

        EvidenceFile nidFile = saveEvidence(nidStored, userId, tech.getId(), EvidenceKind.NID);
        EvidenceFile selfieFile = saveEvidence(selfieStored, userId, tech.getId(), EvidenceKind.SELFIE);
        tech.setNidPhotoId(nidFile.getId());
        tech.setSelfiePhotoId(selfieFile.getId());
        if (certStored != null) {
            EvidenceFile certFile = saveEvidence(certStored, userId, tech.getId(), EvidenceKind.CERTIFICATE);
            tech.setCertificatePhotoId(certFile.getId());
        }
        technicians.save(tech);

        // Replace prior references if re-applying
        List<TechnicianReference> oldRefs = references.findByTechnicianId(tech.getId());
        if (!oldRefs.isEmpty()) references.deleteAll(oldRefs);

        String applicantName = !blank(applicant.getName()) ? applicant.getName() : "An applicant";
        createAndNotifyReference(tech.getId(), cmd.ref1Name().trim(), phone1, applicantName);
        createAndNotifyReference(tech.getId(), cmd.ref2Name().trim(), phone2, applicantName);
        return tech;
    }

    public boolean confirmReference(String phone, String code) {
        String normalized = normalizePhone(phone);
        if (normalized == null || blank(code)) return false;
        Optional<TechnicianReference> found = references.findByCodeIgnoreCase(code.trim().toUpperCase(Locale.ROOT));
        if (found.isEmpty()) return false;
        TechnicianReference ref = found.get();
        if (!normalized.equals(ref.getPhone())) return false;
        if (!ref.isConfirmed()) {
            ref.setConfirmed(true);
            ref.setConfirmedAt(Instant.now());
            references.save(ref);
        }
        return true;
    }

    public Technician markDocsChecked(Long technicianId) {
        Technician t = findOrThrow(technicianId);
        if (t.getVerificationStatus() != VerificationStatus.APPLIED) {
            throw new IllegalStateException("Only APPLIED technicians can be marked docs checked.");
        }
        t.setVerificationStatus(VerificationStatus.DOCS_CHECKED);
        return technicians.save(t);
    }

    public SkillTestRecord recordSkillTest(Long technicianId, LocalDate testDate, Long inspectorUserId,
                                           String inspectorName, String trade, int score, String notes,
                                           boolean passed) {
        Technician t = findOrThrow(technicianId);
        if (t.getVerificationStatus() != VerificationStatus.DOCS_CHECKED
                && t.getVerificationStatus() != VerificationStatus.SKILL_TEST_PASSED) {
            throw new IllegalStateException("Documents must be checked before recording a skill test.");
        }
        if (testDate == null) throw new IllegalArgumentException("Test date is required.");
        if (blank(inspectorName)) throw new IllegalArgumentException("Inspector name is required.");
        if (blank(trade)) throw new IllegalArgumentException("Trade is required.");
        if (score < 0 || score > 100) throw new IllegalArgumentException("Score must be between 0 and 100.");

        SkillTestRecord record = new SkillTestRecord();
        record.setTechnicianId(technicianId);
        record.setTestDate(testDate);
        record.setInspectorUserId(inspectorUserId);
        record.setInspectorName(inspectorName.trim());
        record.setTrade(trade.trim());
        record.setScore(score);
        record.setPassed(passed);
        record.setNotes(notes == null ? "" : notes.trim());
        SkillTestRecord saved = skillTests.save(record);

        if (passed && t.getVerificationStatus() == VerificationStatus.DOCS_CHECKED) {
            t.setVerificationStatus(VerificationStatus.SKILL_TEST_PASSED);
            technicians.save(t);
        }
        return saved;
    }

    public Technician verify(Long technicianId) {
        Technician t = findOrThrow(technicianId);
        if (t.getVerificationStatus() != VerificationStatus.SKILL_TEST_PASSED) {
            throw new IllegalStateException("Technician must pass the skill test before verification.");
        }
        t.setVerificationStatus(VerificationStatus.VERIFIED);
        t.setVerifiedAt(Instant.now());
        t.setRejectionReason(null);
        t.setTrustScore(TrustScoreCalculator.calculate(t));
        technicians.save(t);

        users.findById(t.getUserId()).ifPresent(u -> {
            if (u.getRole() != Role.ADMIN && u.getRole() != Role.INSPECTOR) {
                u.setRole(Role.TECHNICIAN);
                users.save(u);
            }
        });
        return t;
    }

    public Technician reject(Long technicianId, String reason) {
        if (blank(reason)) throw new IllegalArgumentException("Please provide a rejection reason.");
        Technician t = findOrThrow(technicianId);
        if (t.getVerificationStatus() == VerificationStatus.VERIFIED) {
            throw new IllegalStateException("Cannot reject an already verified technician.");
        }
        t.setVerificationStatus(VerificationStatus.REJECTED);
        t.setRejectionReason(reason.trim());
        return technicians.save(t);
    }

    public TrainingRecord addTraining(Long technicianId, LocalDate date, String topic,
                                      Long inspectorUserId, String inspectorName, String notes) {
        findOrThrow(technicianId);
        if (date == null) throw new IllegalArgumentException("Training date is required.");
        if (blank(topic)) throw new IllegalArgumentException("Training topic is required.");
        if (blank(inspectorName)) throw new IllegalArgumentException("Inspector name is required.");

        TrainingRecord r = new TrainingRecord();
        r.setTechnicianId(technicianId);
        r.setTrainingDate(date);
        r.setTopic(topic.trim());
        r.setInspectorUserId(inspectorUserId);
        r.setInspectorName(inspectorName.trim());
        r.setNotes(notes == null ? "" : notes.trim());
        return trainings.save(r);
    }

    @Transactional(readOnly = true)
    public Optional<Technician> findByUserId(Long userId) {
        return technicians.findByUserId(userId);
    }

    @Transactional(readOnly = true)
    public List<TechnicianReference> referencesFor(Long technicianId) {
        return references.findByTechnicianId(technicianId);
    }

    @Transactional(readOnly = true)
    public List<SkillTestRecord> skillTestsFor(Long technicianId) {
        return skillTests.findByTechnicianIdOrderByTestDateDesc(technicianId);
    }

    @Transactional(readOnly = true)
    public List<TrainingRecord> trainingsFor(Long technicianId) {
        return trainings.findByTechnicianIdOrderByTrainingDateDesc(technicianId);
    }

    private Technician findOrThrow(Long technicianId) {
        return technicians.findById(technicianId)
                .orElseThrow(() -> new IllegalArgumentException("Technician not found."));
    }

    private EvidenceFile saveEvidence(EvidenceStorage.StoredFile stored, Long ownerUserId, Long technicianId,
                                      EvidenceKind kind) {
        EvidenceFile ef = new EvidenceFile();
        ef.setStorageKey(stored.storageKey());
        ef.setContentType(stored.contentType());
        ef.setOwnerUserId(ownerUserId);
        ef.setTechnicianId(technicianId);
        ef.setKind(kind);
        return evidenceFiles.save(ef);
    }

    private void createAndNotifyReference(Long techId, String name, String phone, String applicantName) {
        TechnicianReference ref = new TechnicianReference();
        ref.setTechnicianId(techId);
        ref.setName(name);
        ref.setPhone(phone);
        ref.setCode(generateCode());
        references.save(ref);
        notifier.notify(phone, MessageTemplates.referenceConfirmRequest(applicantName, ref.getCode()));
    }

    private String generateCode() {
        for (int attempt = 0; attempt < 10; attempt++) {
            StringBuilder sb = new StringBuilder(6);
            for (int i = 0; i < 6; i++) {
                sb.append(CODE_CHARS.charAt(RANDOM.nextInt(CODE_CHARS.length())));
            }
            String candidate = sb.toString();
            if (references.findByCodeIgnoreCase(candidate).isEmpty()) return candidate;
        }
        return UUID.randomUUID().toString().substring(0, 6).toUpperCase(Locale.ROOT);
    }

    static String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String digits = raw.replaceAll("\\D", "");
        if (digits.matches("01\\d{9}")) digits = "88" + digits;
        return digits.matches("8801\\d{9}") ? digits : null;
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
