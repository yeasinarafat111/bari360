package com.southpawn.bari360.payment;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "disputes", indexes = {@Index(columnList = "paymentId"), @Index(columnList = "inspectorId")})
@Getter
@Setter
@NoArgsConstructor
public class Dispute {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long paymentId;

    @Column(nullable = false)
    private Long jobId;

    @Column(nullable = false)
    private Long openedBy;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private DisputeStatus status = DisputeStatus.OPEN;

    private Long inspectorId;

    @Enumerated(EnumType.STRING)
    private Verdict verdict;

    @Enumerated(EnumType.STRING)
    private Remedy remedy;

    @Column(length = 1000)
    private String verdictNote;

    /** Set when a free redo was ordered. */
    private Long redoJobId;

    @Column(nullable = false)
    private Instant openedAt = Instant.now();

    private Instant assignedAt;
    private Instant resolvedAt;

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
