package com.southpawn.bari360.auth;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Optional;

/** "Remember me for 30 days": a random token in an HttpOnly cookie; only its hash is kept. Revoked on sign-out. */
@Service
public class RememberMeService {
    public static final Duration TTL = Duration.ofDays(30);
    private final SecureRandom rnd = new SecureRandom();
    private final RememberTokenRepository tokens;
    private final UserRepository users;
    private final Clock clock;

    public RememberMeService(RememberTokenRepository tokens, UserRepository users, Clock clock) {
        this.tokens = tokens;
        this.users = users;
        this.clock = clock;
    }

    /** Returns the cookie value "id.token". */
    @Transactional
    public String issue(Long userId) {
        byte[] raw = new byte[32];
        rnd.nextBytes(raw);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        var t = new RememberToken();
        t.setUserId(userId);
        t.setTokenHash(hash(token));
        t.setExpiresAt(clock.instant().plus(TTL));
        tokens.deleteByExpiresAtBefore(clock.instant());
        return tokens.save(t).getId() + "." + token;
    }

    @Transactional(readOnly = true)
    public Optional<User> resolve(String cookieValue) {
        if (cookieValue == null) return Optional.empty();
        int dot = cookieValue.indexOf('.');
        if (dot < 1) return Optional.empty();
        try {
            long id = Long.parseLong(cookieValue.substring(0, dot));
            return tokens.findByIdAndTokenHash(id, hash(cookieValue.substring(dot + 1)))
                    .filter(t -> clock.instant().isBefore(t.getExpiresAt()))
                    .flatMap(t -> users.findById(t.getUserId()))
                    .filter(u -> u.getLockedUntil() == null || clock.instant().isAfter(u.getLockedUntil()));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    /** Sign-out: every remembered browser of this user is forgotten. */
    @Transactional
    public void revokeAll(Long userId) {
        tokens.deleteByUserId(userId);
    }

    private static String hash(String token) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
