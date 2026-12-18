package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "skill_test_records")
@Getter
@Setter
@NoArgsConstructor
public class SkillTestRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long technicianId;

    @Column(nullable = false)
    private LocalDate testDate;

    private Long inspectorUserId;

    @Column(nullable = false)
    private String inspectorName;

    @Column(nullable = false)
    private String trade;

    private int score; // 0-100

    private boolean passed;

    @Column(length = 1000)
    private String notes;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
