package com.southpawn.bari360.applink;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "subscriptions")
@Getter
@Setter
@NoArgsConstructor
public class Subscription {

    @Id
    private Long landlordId;

    /** The Applink address, opaque (may be "tel:<base64>:operator"), exactly as Applink returned it. Never log it unmasked. */
    @Column(length = 255)
    private String subscriberId;

    /** Which Applink app this row belongs to: MAIN (landlord plan) or ALERTS (free alerts for tenants/technicians). */
    @Column(length = 10)
    private String appKey = "MAIN";

    private String status; // as reported by Applink
    private Instant statusUpdatedAt; // timestamp of the notification that set status; older ones are ignored
    private Instant lastChargedAt;
    /** When this row was last confirmed by Applink: a notification or the reconcile job. Null = never. */
    private Instant lastConfirmedAt;

    // Consent evidence for the charge, stored before the OTP is requested
    @Column(length = 300)
    private String consentText; // the exact wording the landlord ticked
    private LocalDateTime consentAt; // wall-clock time in Asia/Dhaka
    private String consentPhone; // the number the OTP was sent to

    // Pending Applink OTP (kept server-side, never sent to the browser)
    private String otpReferenceNo;
    private Instant otpRequestedAt;
    private int otpAttempts;

    /** True for rows created by ProdDemoSeeder (BARI360_DEMO_DATA=true). Shown with a small "Demo" badge. */
    @Column(nullable = false, columnDefinition = "boolean default false")
    private boolean demo;
}
