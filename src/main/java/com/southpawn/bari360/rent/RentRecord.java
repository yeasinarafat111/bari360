package com.southpawn.bari360.rent;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "rent_records")
@Getter
@Setter
@NoArgsConstructor
public class RentRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long tenancyId;

    @Column(name = "rent_month", nullable = false, length = 7)
    private String month; // YYYY-MM

    private BigDecimal amount;
    private LocalDate paidOn; // null = unpaid

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
