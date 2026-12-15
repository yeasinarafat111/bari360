package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "technicians")
@Getter
@Setter
@NoArgsConstructor
public class Technician {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    private String trade; // plumber, electrician, AC, lift, CCTV, solar

    @Column(length = 4)
    private String nidLast4;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private VerificationStatus verificationStatus = VerificationStatus.PENDING;

    private String area; // e.g. Mirpur, Dhanmondi

    /** True for seeded demo rows, shown with a "Demo" badge. */
    private boolean demo;

    private double rating;
}
