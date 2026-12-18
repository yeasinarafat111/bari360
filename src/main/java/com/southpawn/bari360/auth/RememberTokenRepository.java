package com.southpawn.bari360.auth;

import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.Optional;

public interface RememberTokenRepository extends JpaRepository<RememberToken, Long> {
    Optional<RememberToken> findByIdAndTokenHash(Long id, String tokenHash);

    void deleteByUserId(Long userId);

    void deleteByExpiresAtBefore(Instant cutoff);
}
