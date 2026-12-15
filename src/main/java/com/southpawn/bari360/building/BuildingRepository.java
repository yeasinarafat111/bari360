package com.southpawn.bari360.building;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface BuildingRepository extends JpaRepository<Building, Long> {
    Optional<Building> findByBariCode(String bariCode);

    List<Building> findByOwnerId(Long ownerId);

    boolean existsByBariCode(String bariCode);
}
