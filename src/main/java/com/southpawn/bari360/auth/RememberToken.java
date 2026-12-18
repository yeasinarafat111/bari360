package com.southpawn.bari360.auth;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

/** A "remember me" login: only the SHA-256 of the random token is stored, so a database leak cannot be replayed. */
@Entity
@Table(name = "remember_tokens", indexes = @Index(columnList = "userId"))
@Getter
@Setter
@NoArgsConstructor
public class RememberToken {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(nullable = false)
    private Long userId;
    @Column(nullable = false, length = 64)
    private String tokenHash;
    @Column(nullable = false)
    private Instant expiresAt;
}
