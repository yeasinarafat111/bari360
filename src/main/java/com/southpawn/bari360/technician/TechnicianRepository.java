package com.southpawn.bari360.technician;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface TechnicianRepository extends JpaRepository<Technician, Long> {
    List<Technician> findByTradeAndVerificationStatus(String trade, VerificationStatus status);
}
