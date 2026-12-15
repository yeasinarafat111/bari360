package com.southpawn.bari360.applink;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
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

    private String status; // as reported by Applink
    private Instant lastChargedAt;
    private String otpReferenceNo;
}
