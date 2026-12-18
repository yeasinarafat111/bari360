package com.southpawn.bari360.technician;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface EvidenceFileRepository extends JpaRepository<EvidenceFile, Long> {
    List<EvidenceFile> findByJobId(Long jobId);

    List<EvidenceFile> findByJobIdAndKind(Long jobId, EvidenceKind kind);

    List<EvidenceFile> findByExtraWorkId(Long extraWorkId);

    List<EvidenceFile> findByTechnicianId(Long technicianId);
}
