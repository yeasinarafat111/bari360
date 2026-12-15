package com.southpawn.bari360.rent;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RentRecordRepository extends JpaRepository<RentRecord, Long> {
    List<RentRecord> findByTenancyId(Long tenancyId);

    List<RentRecord> findByPaidOnIsNull();
}
