package com.southpawn.bari360.technician;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ExtraWorkRequestRepository extends JpaRepository<ExtraWorkRequest, Long> {
    List<ExtraWorkRequest> findByJobIdOrderByCreatedAtDesc(Long jobId);
}
