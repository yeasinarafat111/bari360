package com.southpawn.bari360.payment;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DisputePhotoRepository extends JpaRepository<DisputePhoto, Long> {
    List<DisputePhoto> findByDisputeIdAndSourceOrderByIdAsc(Long disputeId, DisputePhoto.Source source);

    long countByDisputeId(Long disputeId);
}
