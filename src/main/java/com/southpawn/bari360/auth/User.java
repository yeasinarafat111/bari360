package com.southpawn.bari360.auth;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
public class User {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 13)
    private String phone; // 8801XXXXXXXXX: identifies the account and is shown for trust, never used to address Applink

    private String name;
    private String email;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    private boolean verified;

    @Column(nullable = false)
    private Instant createdAt = Instant.now();

    /** BCrypt hash of the 6-digit PIN. Null for an account created before PIN login. Never logged or shown. */
    @Column(length = 100)
    private String pinHash;

    private int failedLogins;
    private Instant lockedUntil;

    /** Applink address of the main app, opaque (may be "tel:<base64>:operator"). Stored exactly as Applink gave it. */
    @Column(length = 255)
    private String subscriberId;

    /** Same, for the optional free-alerts app. */
    @Column(length = 255)
    private String alertsSubscriberId;

    /** Where SMS to this person goes (and where an opt-out is keyed): the opaque Applink address, never the phone. */
    public String smsAddress() {
        return subscriberId != null ? subscriberId : alertsSubscriberId;
    }

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
