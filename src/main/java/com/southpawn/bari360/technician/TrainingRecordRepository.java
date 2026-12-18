package com.southpawn.bari360.technician;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface TrainingRecordRepository extends JpaRepository<TrainingRecord, Long> {
    List<TrainingRecord> findByTechnicianIdOrderByTrainingDateDesc(Long technicianId);
}
