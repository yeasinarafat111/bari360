package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "evidence_files")
@Getter
@Setter
@NoArgsConstructor
public class EvidenceFile {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String storageKey;

    @Column(nullable = false)
    private String contentType;

    @Column(nullable = false)
    private Long ownerUserId;

    private Long technicianId;

    private Long jobId;

    private Long extraWorkId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private EvidenceKind kind;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
