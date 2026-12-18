package com.southpawn.bari360.technician;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.building.Flat;
import com.southpawn.bari360.building.FlatRepository;
import com.southpawn.bari360.tenancy.Tenancy;
import com.southpawn.bari360.tenancy.TenancyRepository;
import com.southpawn.bari360.tenancy.TenancyStatus;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.*;
import java.util.function.BiConsumer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

/**
 * Orchestrates the job lifecycle through JobStateMachine, rental landlord-first approval,
 * start/finish codes, before/after photo evidence, extra work (including AC gas refill checks),
 * post-close ratings, and JobEvent publication.
 */
@Service
@Transactional
public class JobWorkflowService {
    private static final Logger log = LoggerFactory.getLogger(JobWorkflowService.class);
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JobRepository jobs;
    private final TechnicianRepository technicians;
    private final UserRepository users;
    private final TenancyRepository tenancies;
    private final FlatRepository flats;
    private final BuildingRepository buildings;
    private final EvidenceFileRepository evidenceFiles;
    private final ExtraWorkRequestRepository extraWorks;
    private final EvidenceStorage storage;
    private final List<JobEventListener> listeners;

    public JobWorkflowService(JobRepository jobs,
                              TechnicianRepository technicians,
                              UserRepository users,
                              TenancyRepository tenancies,
                              FlatRepository flats,
                              BuildingRepository buildings,
                              EvidenceFileRepository evidenceFiles,
                              ExtraWorkRequestRepository extraWorks,
                              EvidenceStorage storage,
                              List<JobEventListener> listeners) {
        this.jobs = jobs;
        this.technicians = technicians;
        this.users = users;
        this.tenancies = tenancies;
        this.flats = flats;
        this.buildings = buildings;
        this.evidenceFiles = evidenceFiles;
        this.extraWorks = extraWorks;
        this.storage = storage;
        this.listeners = listeners;
    }

    public Job requestJob(Long requesterId, Long technicianId, String description) {
        if (technicianId == null) throw new IllegalArgumentException("Choose a technician.");
        Technician tech = technicians.findById(technicianId)
                .filter(t -> t.getVerificationStatus() == VerificationStatus.VERIFIED)
                .orElseThrow(() -> new IllegalArgumentException("Verified technician not found."));
        if (blank(description)) throw new IllegalArgumentException("Describe the problem.");

        Job j = new Job();
        j.setRequesterId(requesterId);
        j.setTechnicianId(tech.getId());
        j.setDescription(description.trim());
        j.setStatus(JobStatus.REQUESTED);

        // Rental rule: if requester is a tenant with an approved tenancy, route to landlord first
        Optional<User> requester = users.findById(requesterId);
        if (requester.isPresent() && requester.get().getRole() == Role.TENANT) {
            findApprovedTenancyBuilding(requesterId).ifPresent(tb -> {
                j.setFlatId(tb.flat().getId());
                j.setBuildingId(tb.building().getId());
                j.setLandlordId(tb.building().getOwnerId());
                j.setLandlordApproval(LandlordApproval.PENDING);
            });
        }

        Job saved = jobs.save(j);
        if (saved.isAwaitingLandlord()) {
            publish(saved, null, null, false, false, JobEventListener::onLandlordApprovalNeeded);
        } else {
            publish(saved, null, null, false, false, JobEventListener::onBooked);
        }
        return saved;
    }

    public Job landlordDecide(Long landlordId, Long jobId, LandlordApproval decision) {
        Job j = findJob(jobId);
        if (j.getLandlordId() == null || !j.getLandlordId().equals(landlordId)) {
            throw new IllegalStateException("Only the building landlord can approve this repair request.");
        }
        if (!j.isAwaitingLandlord()) {
            throw new IllegalStateException("This job is not waiting for landlord approval.");
        }
        if (decision != LandlordApproval.LANDLORD_PAYS && decision != LandlordApproval.TENANT_PAYS
                && decision != LandlordApproval.REJECTED) {
            throw new IllegalArgumentException("Choose landlord pays, tenant pays, or reject.");
        }
        j.setLandlordApproval(decision);
        if (decision == LandlordApproval.REJECTED) {
            JobStateMachine.requireTransition(j.getStatus(), JobStatus.CANCELLED);
            j.setStatus(JobStatus.CANCELLED);
            jobs.save(j);
            publish(j, null, "rejected by landlord", false, false, JobEventListener::onStatusChanged);
        } else {
            jobs.save(j);
            String payerLabel = decision == LandlordApproval.LANDLORD_PAYS ? "landlord pays" : "tenant pays";
            publish(j, null, payerLabel, false, true, JobEventListener::onLandlordApproved);
        }
        return j;
    }

    public Job quote(Long techUserId, Long jobId, String rateCardCode, BigDecimal customPrice) {
        Job j = findJob(jobId);
        Technician tech = requireAssignedTechnician(techUserId, j);
        if (j.isAwaitingLandlord()) {
            throw new IllegalStateException("Waiting for landlord approval before quoting.");
        }
        JobStateMachine.requireTransition(j.getStatus(), JobStatus.QUOTED);

        RateCard.RateItem item = RateCard.find(tech.getTrade(), rateCardCode);
        BigDecimal finalPrice = customPrice;
        if (finalPrice == null && item != null) {
            finalPrice = item.standardPrice();
        }
        if (finalPrice == null || finalPrice.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Choose a rate card item or enter a valid BDT price.");
        }

        j.setRateCardItem(item != null ? item.label() : (blank(rateCardCode) ? "Custom quote" : rateCardCode.trim()));
        j.setPrice(finalPrice.setScale(2, RoundingMode.HALF_UP));
        j.setStatus(JobStatus.QUOTED);
        jobs.save(j);
        publish(j, null, j.getRateCardItem(), false, false, JobEventListener::onQuoted);
        return j;
    }

    public Job acceptQuote(Long actorUserId, Long jobId) {
        Job j = findJob(jobId);
        requireCustomerOrPayingLandlord(actorUserId, j);
        JobStateMachine.requireTransition(j.getStatus(), JobStatus.ACCEPTED);

        String startCode = generate4DigitCode();
        j.setStartCode(startCode);
        j.setStatus(JobStatus.ACCEPTED);
        jobs.save(j);
        publish(j, startCode, null, false, false, JobEventListener::onAccepted);
        return j;
    }

    public Job startJob(Long techUserId, Long jobId, String enteredStartCode, List<MultipartFile> beforePhotos) {
        Job j = findJob(jobId);
        requireAssignedTechnician(techUserId, j);
        JobStateMachine.requireTransition(j.getStatus(), JobStatus.STARTED);
        if (blank(enteredStartCode) || !enteredStartCode.trim().equals(j.getStartCode())) {
            throw new IllegalArgumentException("Start code does not match. Ask the customer for the 4-digit code.");
        }
        storeJobPhotos(techUserId, j.getId(), null, EvidenceKind.BEFORE, beforePhotos);

        String finishCode = generate4DigitCode();
        j.setFinishCode(finishCode);
        j.setStatus(JobStatus.STARTED);
        jobs.save(j);
        publish(j, finishCode, null, false, false, JobEventListener::onStarted);
        return j;
    }

    public Job completeJob(Long techUserId, Long jobId, String enteredFinishCode,
                           List<MultipartFile> beforePhotos, List<MultipartFile> afterPhotos) {
        Job j = findJob(jobId);
        requireAssignedTechnician(techUserId, j);
        JobStateMachine.requireTransition(j.getStatus(), JobStatus.COMPLETED);
        if (blank(enteredFinishCode) || !enteredFinishCode.trim().equals(j.getFinishCode())) {
            throw new IllegalArgumentException("Finish code does not match. Ask the customer for the 4-digit code.");
        }
        storeJobPhotos(techUserId, j.getId(), null, EvidenceKind.BEFORE, beforePhotos);
        storeJobPhotos(techUserId, j.getId(), null, EvidenceKind.AFTER, afterPhotos);

        boolean hasBefore = !evidenceFiles.findByJobIdAndKind(j.getId(), EvidenceKind.BEFORE).isEmpty();
        boolean hasAfter = !evidenceFiles.findByJobIdAndKind(j.getId(), EvidenceKind.AFTER).isEmpty();
        if (!hasBefore || !hasAfter) {
            throw new IllegalArgumentException("Both before and after photos are required to complete the job.");
        }

        j.setStatus(JobStatus.COMPLETED);
        j.setCompletedAt(Instant.now());
        jobs.save(j);
        publish(j, null, null, false, false, JobEventListener::onStatusChanged);
        return j;
    }

    public Job closeJob(Long actorUserId, Long jobId) {
        Job j = findJob(jobId);
        requireCustomerOrPayingLandlord(actorUserId, j);
        JobStateMachine.requireTransition(j.getStatus(), JobStatus.CLOSED);

        j.setStatus(JobStatus.CLOSED);
        j.setClosedAt(Instant.now());
        jobs.save(j);

        recomputeTechnicianTrust(j.getTechnicianId());
        publish(j, null, null, false, false, JobEventListener::onClosed);
        return j;
    }

    public Job cancelJob(SessionUser actor, Long jobId) {
        Job j = findJob(jobId);
        if (!isJobPartyOrAdmin(actor, j)) {
            throw new IllegalStateException("You are not allowed to cancel this job.");
        }
        JobStateMachine.requireTransition(j.getStatus(), JobStatus.CANCELLED);
        j.setStatus(JobStatus.CANCELLED);
        jobs.save(j);
        publish(j, null, null, false, false, JobEventListener::onStatusChanged);
        return j;
    }

    public ExtraWorkRequest raiseExtraWork(Long techUserId, Long jobId, String reason, BigDecimal price,
                                           boolean acGasRefill, BigDecimal roomTemperature,
                                           MultipartFile gaugePhoto, List<MultipartFile> photos) {
        Job j = findJob(jobId);
        requireAssignedTechnician(techUserId, j);
        if (j.getStatus() != JobStatus.ACCEPTED && j.getStatus() != JobStatus.STARTED) {
            throw new IllegalStateException("Extra work can only be raised on accepted or started jobs.");
        }
        if (blank(reason)) throw new IllegalArgumentException("Explain why extra work is needed.");
        if (price == null || price.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Enter a valid BDT price for extra work.");
        }
        if (acGasRefill) {
            if (roomTemperature == null) {
                throw new IllegalArgumentException("Room temperature is required for an AC gas refill.");
            }
            if (gaugePhoto == null || gaugePhoto.isEmpty()) {
                throw new IllegalArgumentException("A gauge-reading photo with the AC running is required for an AC gas refill.");
            }
        }
        boolean hasAnyExtraPhoto = photos != null && photos.stream().anyMatch(f -> f != null && !f.isEmpty());
        if (!acGasRefill && !hasAnyExtraPhoto) {
            throw new IllegalArgumentException("Upload at least one evidence photo for extra work.");
        }

        ExtraWorkRequest req = new ExtraWorkRequest();
        req.setJobId(j.getId());
        req.setReason(reason.trim());
        req.setPrice(price.setScale(2, RoundingMode.HALF_UP));
        req.setAcGasRefill(acGasRefill);
        req.setRoomTemperature(roomTemperature);
        req.setStatus(ExtraWorkStatus.PENDING);
        req = extraWorks.save(req);

        if (acGasRefill) {
            EvidenceFile gauge = storeSinglePhoto(techUserId, j.getId(), req.getId(), EvidenceKind.AC_GAUGE, gaugePhoto);
            req.setGaugePhotoId(gauge.getId());
            extraWorks.save(req);
        }
        storeJobPhotos(techUserId, j.getId(), req.getId(), EvidenceKind.EXTRA_WORK, photos);

        publish(j, null, req.getReason(), acGasRefill, false, req.getPrice(), JobEventListener::onExtraWorkRequested);
        return req;
    }

    public ExtraWorkRequest decideExtraWork(Long actorUserId, Long extraWorkId, boolean approve) {
        ExtraWorkRequest req = extraWorks.findById(extraWorkId)
                .orElseThrow(() -> new IllegalArgumentException("Extra work request not found."));
        if (req.getStatus() != ExtraWorkStatus.PENDING) {
            throw new IllegalStateException("This extra work request has already been decided.");
        }
        Job j = findJob(req.getJobId());
        Long approverId = j.extraWorkApproverId();
        if (!actorUserId.equals(approverId)) {
            throw new IllegalStateException("Only the customer (or building landlord) can decide this extra work.");
        }

        req.setStatus(approve ? ExtraWorkStatus.APPROVED : ExtraWorkStatus.REJECTED);
        req.setDecidedByUserId(actorUserId);
        req.setDecidedAt(Instant.now());
        extraWorks.save(req);

        if (approve) {
            BigDecimal current = j.getPrice() == null ? BigDecimal.ZERO : j.getPrice();
            j.setPrice(current.add(req.getPrice()));
            jobs.save(j);
        }
        publish(j, null, req.getReason(), req.isAcGasRefill(), approve, req.getPrice(),
                JobEventListener::onExtraWorkDecided);
        return req;
    }

    public Job rateJob(Long actorUserId, Long jobId, int stars, String comment) {
        if (stars < 1 || stars > 5) {
            throw new IllegalArgumentException("Rating must be between 1 and 5.");
        }
        Job j = findJob(jobId);
        requireCustomerOrPayingLandlord(actorUserId, j);
        if (j.getStatus() != JobStatus.CLOSED) {
            throw new IllegalStateException("You can only rate a job after it is closed.");
        }
        j.setRating(stars);
        if (comment != null && !comment.isBlank()) {
            j.setRatingComment(comment.trim());
        }
        jobs.save(j);
        recomputeTechnicianTrust(j.getTechnicianId());
        return j;
    }

    public void recomputeTechnicianTrust(Long technicianId) {
        if (technicianId == null) return;
        Optional<Technician> found = technicians.findById(technicianId);
        if (found.isEmpty()) return;
        Technician tech = found.get();
        List<Job> techJobs = jobs.findByTechnicianId(technicianId);

        int closedCount = 0;
        int evidenceComplete = 0;
        int redos = 0;
        int disputes = 0;
        int ratedCount = 0;
        int ratingSum = 0;

        for (Job job : techJobs) {
            if (job.getStatus() == JobStatus.CLOSED) {
                closedCount++;
                boolean hasBefore = !evidenceFiles.findByJobIdAndKind(job.getId(), EvidenceKind.BEFORE).isEmpty();
                boolean hasAfter = !evidenceFiles.findByJobIdAndKind(job.getId(), EvidenceKind.AFTER).isEmpty();
                if (hasBefore && hasAfter) evidenceComplete++;
                if (job.isRedo()) redos++;
                if (job.isDisputeLost()) disputes++;
            }
            if (job.getRating() != null) {
                ratedCount++;
                ratingSum += job.getRating();
            }
        }

        tech.setCompletedJobs(closedCount);
        tech.setEvidenceCompleteJobs(evidenceComplete);
        tech.setRedoCount(redos);
        tech.setDisputeLosses(disputes);
        tech.setRatingCount(ratedCount);
        if (ratedCount > 0) {
            tech.setRating(BigDecimal.valueOf((double) ratingSum / ratedCount)
                    .setScale(2, RoundingMode.HALF_UP).doubleValue());
        }
        tech.setTrustScore(TrustScoreCalculator.calculate(tech));
        technicians.save(tech);
    }

    @Transactional(readOnly = true)
    public Optional<Job> findForParty(SessionUser actor, Long jobId) {
        return jobs.findById(jobId).filter(j -> isJobPartyOrAdmin(actor, j));
    }

    @Transactional(readOnly = true)
    public List<EvidenceFile> evidenceForJob(Long jobId) {
        return evidenceFiles.findByJobId(jobId);
    }

    @Transactional(readOnly = true)
    public List<ExtraWorkRequest> extraWorkForJob(Long jobId) {
        return extraWorks.findByJobIdOrderByCreatedAtDesc(jobId);
    }

    private record TenancyBuilding(Flat flat, Building building) {}

    private Optional<TenancyBuilding> findApprovedTenancyBuilding(Long tenantId) {
        for (Tenancy t : tenancies.findByTenantId(tenantId)) {
            if (t.getStatus() == TenancyStatus.APPROVED) {
                Optional<Flat> flat = flats.findById(t.getFlatId());
                if (flat.isPresent()) {
                    Optional<Building> b = buildings.findById(flat.get().getBuildingId());
                    if (b.isPresent()) return Optional.of(new TenancyBuilding(flat.get(), b.get()));
                }
            }
        }
        return Optional.empty();
    }

    private Job findJob(Long jobId) {
        return jobs.findById(jobId).orElseThrow(() -> new IllegalArgumentException("Job not found."));
    }

    private Technician requireAssignedTechnician(Long techUserId, Job j) {
        Technician tech = technicians.findByUserId(techUserId)
                .filter(t -> t.getId().equals(j.getTechnicianId()))
                .orElseThrow(() -> new IllegalStateException("Only the assigned technician can perform this action."));
        return tech;
    }

    private void requireCustomerOrPayingLandlord(Long actorUserId, Job j) {
        boolean isRequester = j.getRequesterId().equals(actorUserId);
        boolean isPayingLandlord = j.getLandlordId() != null && j.getLandlordId().equals(actorUserId)
                && j.getLandlordApproval() == LandlordApproval.LANDLORD_PAYS;
        if (!isRequester && !isPayingLandlord) {
            throw new IllegalStateException("Only the customer can perform this action.");
        }
    }

    private boolean isJobPartyOrAdmin(SessionUser actor, Job j) {
        if (actor == null) return false;
        if (actor.role() == Role.ADMIN || actor.role() == Role.INSPECTOR) return true;
        if (j.getRequesterId().equals(actor.id())) return true;
        if (j.getLandlordId() != null && j.getLandlordId().equals(actor.id())) return true;
        return technicians.findByUserId(actor.id())
                .map(t -> t.getId().equals(j.getTechnicianId())).orElse(false);
    }

    private void storeJobPhotos(Long ownerUserId, Long jobId, Long extraWorkId, EvidenceKind kind,
                                List<MultipartFile> files) {
        if (files == null) return;
        for (MultipartFile f : files) {
            if (f != null && !f.isEmpty()) {
                storeSinglePhoto(ownerUserId, jobId, extraWorkId, kind, f);
            }
        }
    }

    private EvidenceFile storeSinglePhoto(Long ownerUserId, Long jobId, Long extraWorkId, EvidenceKind kind,
                                          MultipartFile file) {
        EvidenceStorage.StoredFile stored = storage.store(file);
        EvidenceFile ef = new EvidenceFile();
        ef.setStorageKey(stored.storageKey());
        ef.setContentType(stored.contentType());
        ef.setOwnerUserId(ownerUserId);
        ef.setJobId(jobId);
        ef.setExtraWorkId(extraWorkId);
        ef.setKind(kind);
        return evidenceFiles.save(ef);
    }

    private void publish(Job j, String code, String note, boolean acGasRefill, boolean approved,
                         BiConsumer<JobEventListener, JobEvent> call) {
        publish(j, code, note, acGasRefill, approved, j.getPrice(), call);
    }

    private void publish(Job j, String code, String note, boolean acGasRefill, boolean approved, BigDecimal price,
                         BiConsumer<JobEventListener, JobEvent> call) {
        JobEvent event = eventFor(j, code, note, acGasRefill, approved, price);
        for (JobEventListener l : listeners) {
            try {
                call.accept(l, event);
            } catch (RuntimeException ex) {
                log.warn("job listener {} failed: {}", l.getClass().getSimpleName(), ex.toString());
            }
        }
    }

    private JobEvent eventFor(Job j, String code, String note, boolean acGasRefill, boolean approved, BigDecimal price) {
        Technician t = technicians.findById(j.getTechnicianId()).orElseThrow();
        User techUser = users.findById(t.getUserId()).orElse(null);
        User requester = users.findById(j.getRequesterId()).orElse(null);
        User landlord = j.getLandlordId() != null ? users.findById(j.getLandlordId()).orElse(null) : null;
        return new JobEvent(
                j.getId(),
                requester != null ? requester.getPhone() : null,
                requester != null && !blank(requester.getName()) ? requester.getName() : "Customer",
                techUser != null ? techUser.getPhone() : null,
                techUser != null && !blank(techUser.getName()) ? techUser.getName() : "Technician",
                landlord != null ? landlord.getPhone() : null,
                t.getTrade(),
                j.getStatus(),
                price,
                code,
                note,
                acGasRefill,
                approved);
    }

    private static String generate4DigitCode() {
        return String.format("%04d", 1000 + RANDOM.nextInt(9000));
    }

    private static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
