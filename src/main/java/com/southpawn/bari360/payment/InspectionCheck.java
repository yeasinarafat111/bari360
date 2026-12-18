package com.southpawn.bari360.payment;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** One answered line of the inspector's checklist. */
@Entity
@Table(name = "inspection_checks", indexes = @Index(columnList = "disputeId"))
@Getter
@Setter
@NoArgsConstructor
public class InspectionCheck {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long disputeId;

    @Column(nullable = false)
    private String itemKey;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private boolean passed;

    /** Gauge or pressure reading with temperature, or any measurement the item asks for. */
    private String reading;

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
