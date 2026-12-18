package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "extra_work_requests")
@Getter
@Setter
@NoArgsConstructor
public class ExtraWorkRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long jobId;

    @Column(nullable = false, length = 500)
    private String reason;

    @Column(nullable = false)
    private BigDecimal price;

    private boolean acGasRefill;

    /** Required when acGasRefill is true (degrees Celsius). */
    private BigDecimal roomTemperature;

    /** Required when acGasRefill is true: gauge-reading photo with AC running. */
    private Long gaugePhotoId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ExtraWorkStatus status = ExtraWorkStatus.PENDING;

    private Long decidedByUserId;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant decidedAt;

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
