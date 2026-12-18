package com.southpawn.bari360.payment;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Audit trail: who changed a payment, when, from which state to which, and why. Rows are never edited. */
@Entity
@Table(name = "payment_events", indexes = @Index(columnList = "paymentId"))
@Getter
@Setter
@NoArgsConstructor
public class PaymentEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long paymentId;

    /** Null when the system itself acted (the hourly hold job). */
    private Long actorId;

    @Column(nullable = false)
    private String actorLabel;

    @Column(nullable = false)
    private Instant at;

    /** Null for the first event of a payment. */
    @Enumerated(EnumType.STRING)
    private PaymentState fromState;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private PaymentState toState;

    @Column(length = 500)
    private String note;
}
