package com.southpawn.bari360.sms;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** A number that texted "stop". Keyed by phone, so it also works for numbers that never signed up. */
@Entity
@Table(name = "sms_opt_outs")
@Getter
@Setter
@NoArgsConstructor
public class SmsOptOut {

    @Id
    @Column(length = 13)
    private String phone; // 8801XXXXXXXXX

    @Column(nullable = false)
    private Instant optedOutAt;

    public SmsOptOut(String phone, Instant optedOutAt) {
        this.phone = phone;
        this.optedOutAt = optedOutAt;
    }
}
