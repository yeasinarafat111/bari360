package com.southpawn.bari360.auth;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "sign_in_codes")
@Getter
@Setter
@NoArgsConstructor
public class SignInCode {

    @Id
    @Column(length = 13)
    private String phone;

    @Column(nullable = false)
    private String codeHash;

    @Column(nullable = false)
    private Instant expiresAt;

    private int attempts;
}
