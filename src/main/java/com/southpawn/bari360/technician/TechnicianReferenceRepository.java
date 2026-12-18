package com.southpawn.bari360.technician;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TechnicianReferenceRepository extends JpaRepository<TechnicianReference, Long> {
    List<TechnicianReference> findByTechnicianId(Long technicianId);

    Optional<TechnicianReference> findByCodeIgnoreCase(String code);
}
