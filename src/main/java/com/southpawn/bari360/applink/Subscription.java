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

    /** Subscriber phone (8801XXXXXXXXX), as sent by Applink without the "tel:" prefix. */
    private String subscriberId;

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
}
