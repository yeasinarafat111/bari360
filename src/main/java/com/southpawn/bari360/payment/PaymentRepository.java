package com.southpawn.bari360.payment;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    List<Payment> findByJobIdOrderByIdAsc(Long jobId);

    Optional<Payment> findByJobIdAndKind(Long jobId, PaymentKind kind);

    Optional<Payment> findByExtraId(Long extraId);

    List<Payment> findByStateOrderByIdAsc(PaymentState state);

    List<Payment> findByStateAndHoldUntilLessThanEqual(PaymentState state, Instant cutoff);

    List<Payment> findByStateInOrderByIdAsc(Collection<PaymentState> states);

    boolean existsByMethodAndCustomerReferenceIgnoreCaseAndIdNot(
            com.southpawn.bari360.technician.PayoutMethod method, String reference, Long id);
}
