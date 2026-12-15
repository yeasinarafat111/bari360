package com.southpawn.bari360.building;

import java.security.SecureRandom;
import org.springframework.stereotype.Service;

@Service
public class BariCodeService {
    private final SecureRandom random = new SecureRandom();
    private final BuildingRepository buildings;

    public BariCodeService(BuildingRepository buildings) {
        this.buildings = buildings;
    }

    /** Unique random 8-digit code (first digit non-zero). */
    public String generate() {
        for (int i = 0; i < 50; i++) {
            String code = String.valueOf(10_000_000 + random.nextInt(90_000_000));
            if (!buildings.existsByBariCode(code)) return code;
        }
        throw new IllegalStateException("Could not generate a unique Bari Code");
    }
}
