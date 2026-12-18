package com.southpawn.bari360.auth;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.applink.SmsKind;
import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.config.StaffRoles;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Own 6-digit sign-in code, sent via /sms/send (NOT Applink OTP). */
@Service
public class SignInService {

    static final Duration TTL = Duration.ofMinutes(5);
    static final Duration RESEND_GAP = Duration.ofSeconds(30);
    static final int MAX_ATTEMPTS = 5;
    private final SecureRandom rnd = new SecureRandom();

    private final SignInCodeRepository codes;
    private final UserRepository users;
    private final SmsSender sms;
    private final SignInCodeLog codeLog;
    private final Clock clock;
    private final StaffRoles staff;

    public SignInService(SignInCodeRepository codes, UserRepository users, SmsSender sms, SignInCodeLog codeLog,
                         Clock clock, StaffRoles staff) {
        this.staff = staff;
        this.codes = codes;
        this.users = users;
        this.sms = sms;
        this.codeLog = codeLog;
        this.clock = clock;
    }

    /** Accepts 01XXXXXXXXX, 8801XXXXXXXXX, +8801XXXXXXXXX. Returns 8801XXXXXXXXX or null. */
    public static String normalize(String raw) {
        if (raw == null) return null;
        String p = raw.replaceAll("[\\s-]", "");
        if (p.startsWith("+")) p = p.substring(1);
        if (p.matches("01\\d{9}")) p = "88" + p;
        return p.matches("8801\\d{9}") ? p : null;
    }

    public enum Result { SENT, BAD_PHONE, TOO_SOON, SEND_FAILED }

    @Transactional
    public Result requestCode(String rawPhone) {
        String phone = normalize(rawPhone);
        if (phone == null) return Result.BAD_PHONE;
        var existing = codes.findById(phone);
        if (existing.isPresent() && clock.instant().isBefore(existing.get().getExpiresAt().minus(TTL).plus(RESEND_GAP))) {
            return Result.TOO_SOON;
        }
        String code = String.format("%06d", rnd.nextInt(1_000_000));
        var sc = existing.orElseGet(SignInCode::new);
        sc.setPhone(phone);
        sc.setCodeHash(hash(phone, code));
        sc.setExpiresAt(clock.instant().plus(TTL));
        sc.setAttempts(0);
        codes.save(sc);
        codeLog.issued(phone, code);
        if (!sms.send(phone, MessageTemplates.signInCode(code), SmsKind.SIGN_IN)) {
            codes.delete(sc);
            return Result.SEND_FAILED;
        }
        return Result.SENT;
    }

    /** Returns the user when the code is right, creating them if new. */
    @Transactional(noRollbackFor = RuntimeException.class)
    public Optional<User> verifyCode(String rawPhone, String code, Role roleForNewUser) {
        String phone = normalize(rawPhone);
        if (phone == null || code == null) return Optional.empty();
        var sc = codes.findById(phone).orElse(null);
        if (sc == null) return Optional.empty();
        if (clock.instant().isAfter(sc.getExpiresAt()) || sc.getAttempts() >= MAX_ATTEMPTS) {
            codes.delete(sc);
            return Optional.empty();
        }
        sc.setAttempts(sc.getAttempts() + 1);
        if (!MessageDigest.isEqual(hash(phone, code.trim()).getBytes(StandardCharsets.UTF_8),
                sc.getCodeHash().getBytes(StandardCharsets.UTF_8))) {
            codes.save(sc);
            return Optional.empty();
        }
        codes.delete(sc);
        User u = users.findByPhone(phone).orElseGet(() -> {
            var n = new User();
            n.setPhone(phone);
            n.setRole(roleForNewUser == null ? Role.TENANT : roleForNewUser);
            return n;
        });
        // Staff roles come from configuration only (BARI360_ADMIN_PHONES / BARI360_INSPECTOR_PHONES).
        staff.roleFor(phone).ifPresent(u::setRole);
        u.setVerified(true);
        return Optional.of(users.save(u));
    }

    private static String hash(String phone, String code) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest((phone + ":" + code).getBytes(StandardCharsets.UTF_8)));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }
}
