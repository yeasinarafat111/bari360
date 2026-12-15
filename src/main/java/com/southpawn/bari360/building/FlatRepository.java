package com.southpawn.bari360.building;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface FlatRepository extends JpaRepository<Flat, Long> {
    List<Flat> findByBuildingId(Long buildingId);
}
