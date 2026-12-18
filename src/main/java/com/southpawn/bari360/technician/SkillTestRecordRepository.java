package com.southpawn.bari360.technician;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface SkillTestRecordRepository extends JpaRepository<SkillTestRecord, Long> {
    List<SkillTestRecord> findByTechnicianIdOrderByTestDateDesc(Long technicianId);
}
