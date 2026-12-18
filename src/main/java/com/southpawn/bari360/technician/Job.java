package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "jobs")
@Getter
@Setter
@NoArgsConstructor
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long requesterId;

    private Long technicianId;

    /** Set when a tenant requests a repair in an approved rental flat. */
    private Long buildingId;
    private Long flatId;
    private Long landlordId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LandlordApproval landlordApproval = LandlordApproval.NOT_REQUIRED;

    @Column(length = 1000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private JobStatus status = JobStatus.REQUESTED;

    private String rateCardItem;

    private BigDecimal price;

    @Column(length = 4)
    private String startCode;

    @Column(length = 4)
    private String finishCode;

    private Integer rating; // 1..5 after CLOSED

    @Column(length = 500)
    private String ratingComment;

    /** Set on a free redo ordered by an inspector: the job this one repeats. */
    private Long redoOfJobId;

    private boolean redo;
    private boolean disputeLost;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    private Instant completedAt;
    private Instant closedAt;

    public boolean isAwaitingLandlord() {
        return landlordApproval == LandlordApproval.PENDING;
    }

    /** Who approves extra work: landlord when the job is for their building, otherwise the requester. */
    public Long extraWorkApproverId() {
        return landlordId != null ? landlordId : requesterId;
    }

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
