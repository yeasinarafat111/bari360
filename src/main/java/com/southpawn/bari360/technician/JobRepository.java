package com.southpawn.bari360.technician;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface JobRepository extends JpaRepository<Job, Long> {
    List<Job> findByRequesterId(Long requesterId);

    List<Job> findByTechnicianId(Long technicianId);
}
