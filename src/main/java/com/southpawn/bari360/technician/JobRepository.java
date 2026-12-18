package com.southpawn.bari360.technician;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface JobRepository extends JpaRepository<Job, Long> {
    List<Job> findByRequesterId(Long requesterId);

    List<Job> findByTechnicianId(Long technicianId);

    List<Job> findByLandlordId(Long landlordId);
}
