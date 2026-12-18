package com.southpawn.bari360.payment;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DisputeRepository extends JpaRepository<Dispute, Long> {
    boolean existsByPaymentIdAndStatusIn(Long paymentId, Collection<DisputeStatus> statuses);

    Optional<Dispute> findFirstByPaymentIdOrderByIdDesc(Long paymentId);

    List<Dispute> findByStatusInOrderByIdAsc(Collection<DisputeStatus> statuses);

    List<Dispute> findByInspectorIdAndStatusOrderByIdAsc(Long inspectorId, DisputeStatus status);
}
