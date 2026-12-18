package com.southpawn.bari360.technician;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import java.util.Optional;
import org.springframework.core.io.Resource;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Authorises access to uploaded evidence files: owner, admin, inspector, or job parties. */
@Service
@Transactional(readOnly = true)
public class EvidenceAccessService {

    public record AuthorisedResource(EvidenceFile metadata, Resource resource) {}

    private final EvidenceFileRepository files;
    private final JobRepository jobs;
    private final TechnicianRepository technicians;
    private final EvidenceStorage storage;

    public EvidenceAccessService(EvidenceFileRepository files, JobRepository jobs,
                                 TechnicianRepository technicians, EvidenceStorage storage) {
        this.files = files;
        this.jobs = jobs;
        this.technicians = technicians;
        this.storage = storage;
    }

    public boolean canView(SessionUser user, EvidenceFile file) {
        if (user == null || file == null) return false;
        if (user.role() == Role.ADMIN || user.role() == Role.INSPECTOR) return true;
        if (user.id().equals(file.getOwnerUserId())) return true;
        if (file.getJobId() != null) {
            Optional<Job> jobOpt = jobs.findById(file.getJobId());
            if (jobOpt.isPresent()) {
                Job j = jobOpt.get();
                if (user.id().equals(j.getRequesterId())) return true;
                if (j.getLandlordId() != null && user.id().equals(j.getLandlordId())) return true;
                if (j.getTechnicianId() != null) {
                    boolean isTech = technicians.findById(j.getTechnicianId())
                            .map(t -> user.id().equals(t.getUserId())).orElse(false);
                    if (isTech) return true;
                }
            }
        }
        return false;
    }

    public Optional<AuthorisedResource> loadFor(SessionUser user, Long fileId) {
        Optional<EvidenceFile> found = files.findById(fileId);
        if (found.isEmpty()) return Optional.empty();
        EvidenceFile ef = found.get();
        if (!canView(user, ef)) return Optional.empty();
        return storage.load(ef.getStorageKey()).map(r -> new AuthorisedResource(ef, r));
    }

    public Optional<EvidenceFile> findMetadata(Long fileId) {
        return files.findById(fileId);
    }
}
