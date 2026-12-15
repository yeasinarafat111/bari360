package com.southpawn.bari360.rent;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface RentRecordRepository extends JpaRepository<RentRecord, Long> {
    List<RentRecord> findByTenancyId(Long tenancyId);

    List<RentRecord> findByPaidOnIsNull();

    Optional<RentRecord> findByTenancyIdAndMonth(Long tenancyId, String month);
}
