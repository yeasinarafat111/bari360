package com.southpawn.bari360.payment;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** Links an uploaded photo (an EvidenceFile, served by /evidence/{id}) to a dispute, from the customer or the inspector. */
@Entity
@Table(name = "dispute_photos", indexes = @Index(columnList = "disputeId"))
@Getter
@Setter
@NoArgsConstructor
public class DisputePhoto {
    public enum Source { CUSTOMER, INSPECTOR }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long disputeId;

    @Column(nullable = false)
    private Long evidenceFileId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source;
}
