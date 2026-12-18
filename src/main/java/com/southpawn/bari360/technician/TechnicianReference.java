package com.southpawn.bari360.technician;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "technician_references")
@Getter
@Setter
@NoArgsConstructor
public class TechnicianReference {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long technicianId;

    @Column(nullable = false)
    private String name;

    @Column(nullable = false, length = 13)
    private String phone; // 8801XXXXXXXXX

    @Column(nullable = false, unique = true, length = 12)
    private String code;

    private boolean confirmed;
    private Instant confirmedAt;
}
