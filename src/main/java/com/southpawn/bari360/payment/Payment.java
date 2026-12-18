package com.southpawn.bari360.payment;

import com.southpawn.bari360.technician.PayoutMethod;
import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** The money ledger row for one job payment. State changes only through PaymentLedger. */
@Entity
@Table(name = "payments", indexes = {@Index(columnList = "jobId"), @Index(columnList = "state")})
@Getter
@Setter
@NoArgsConstructor
public class Payment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long jobId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentKind kind = PaymentKind.JOB;

    /** Set for kind EXTRA. */
    private Long extraId;

    @Column(nullable = false, precision = 12, scale = 2)
    private BigDecimal amount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentState state = PaymentState.AWAITING_PAYMENT;

    /** The customer (user id) who pays. */
    @Column(nullable = false)
    private Long payerId;

    /** Who gets paid (technician id). Changes to the redo technician when a redo is ordered. */
    @Column(nullable = false)
    private Long technicianId;

    /** How the customer says they paid, and the bank or bKash transaction reference they typed. */
    @Enumerated(EnumType.STRING)
    private PayoutMethod method;

    private String customerReference;
    private Instant referenceSubmittedAt;

    private Instant paidAt;

    /** Job closed time + 3 days. Null until the job is closed. */
    private Instant holdUntil;

    private Instant releaseDueAt;
    private Instant releasedAt;

    /** Transfer reference the admin entered when paying the technician. */
    private String payoutReference;

    @Column(precision = 12, scale = 2)
    private BigDecimal commissionAmount;

    @Column(precision = 12, scale = 2)
    private BigDecimal netAmount;

    /** Transfer reference the admin entered when sending the money back to the customer. */
    private String refundReference;
    private Instant refundRecordedAt;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    @Version
    private Long version;

    public boolean referenceSubmitted() {
        return customerReference != null;
    }

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
