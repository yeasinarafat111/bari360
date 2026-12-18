package com.southpawn.bari360.payment;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface InspectionCheckRepository extends JpaRepository<InspectionCheck, Long> {
    List<InspectionCheck> findByDisputeIdOrderByIdAsc(Long disputeId);
}
