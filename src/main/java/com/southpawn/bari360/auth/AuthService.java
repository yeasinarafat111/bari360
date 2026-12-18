package com.southpawn.bari360.auth;

import com.southpawn.bari360.config.StaffRoles;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Set;

/**
 * Who is this person? Phone + 6-digit PIN (BCrypt). It never calls Applink: proving a phone number is the job of the
 * landlord's one-time subscription binding (SubscriptionService), not of login. Five wrong PINs lock the account for
 * 15 minutes. A PIN is never logged or returned.
 */
@Service
public class AuthService {
    static final int MAX_FAILURES = 5;
    static final Duration LOCK = Duration.ofMinutes(15);
    /** What the sign-up form may create. ADMIN and INSPECTOR are provisioned by the operator, never from a form. */
    static final Set<Role> SELF_SIGNUP = Set.of(Role.LANDLORD, Role.TENANT, Role.TECHNICIAN);

    public enum SignUpStatus { OK, BAD_PHONE, BAD_PIN, BAD_ROLE, TAKEN, RESERVED }
    public enum LoginStatus { OK, BAD_CREDENTIALS, LOCKED }

    public record SignUpResult(SignUpStatus status, User user) {}
    public record LoginResult(LoginStatus status, User user, long minutesLeft) {}

    private final UserRepository users;
    private final PasswordEncoder encoder;
    private final StaffRoles staff;
    private final Clock clock;
    /** Compared against when the phone is unknown, so a missing account takes as long as a wrong PIN. */
    private final String decoyHash;

    public AuthService(UserRepository users, PasswordEncoder encoder, StaffRoles staff, Clock clock) {
        this.users = users;
        this.encoder = encoder;
        this.staff = staff;
        this.clock = clock;
        this.decoyHash = encoder.encode("000000");
    }

    public static boolean validPin(String pin) {
        return pin != null && pin.matches("\\d{6}");
    }

    /** Creates an account. Staff numbers (admin, inspector) are provisioned by the operator, never self-registered. */
    @Transactional
    public SignUpResult register(String rawPhone, String pin, Role role, String name) {
        String phone = PhoneNumbers.normalize(rawPhone);
        if (phone == null) return new SignUpResult(SignUpStatus.BAD_PHONE, null);
        if (!validPin(pin)) return new SignUpResult(SignUpStatus.BAD_PIN, null);
        if (role == null || !SELF_SIGNUP.contains(role)) return new SignUpResult(SignUpStatus.BAD_ROLE, null);
        if (staff.roleFor(phone).isPresent()) return new SignUpResult(SignUpStatus.RESERVED, null);
        if (users.findByPhone(phone).isPresent()) return new SignUpResult(SignUpStatus.TAKEN, null);
        var u = new User();
        u.setPhone(phone);
        u.setName(name == null || name.isBlank() ? null : name.trim());
        u.setRole(role);
        u.setPinHash(encoder.encode(pin));
        return new SignUpResult(SignUpStatus.OK, users.save(u));
    }

    /** noRollbackFor: a failed attempt must still be counted. */
    @Transactional(noRollbackFor = RuntimeException.class)
    public LoginResult login(String rawPhone, String pin) {
        String phone = PhoneNumbers.normalize(rawPhone);
        var found = phone == null ? java.util.Optional.<User>empty() : users.findByPhone(phone);
        if (found.isEmpty() || found.get().getPinHash() == null) {
            encoder.matches(pin == null ? "" : pin, decoyHash);
            return new LoginResult(LoginStatus.BAD_CREDENTIALS, null, 0);
        }
        User u = found.get();
        Instant now = clock.instant();
        if (u.getLockedUntil() != null && now.isBefore(u.getLockedUntil())) {
            long mins = Math.max(1, Duration.between(now, u.getLockedUntil()).plusSeconds(59).toMinutes());
            return new LoginResult(LoginStatus.LOCKED, null, mins);
        }
        if (pin == null || !encoder.matches(pin, u.getPinHash())) {
            u.setFailedLogins(u.getFailedLogins() + 1);
            if (u.getFailedLogins() >= MAX_FAILURES) {
                u.setLockedUntil(now.plus(LOCK));
                u.setFailedLogins(0);
                users.save(u);
                return new LoginResult(LoginStatus.LOCKED, null, LOCK.toMinutes());
            }
            users.save(u);
            return new LoginResult(LoginStatus.BAD_CREDENTIALS, null, 0);
        }
        u.setFailedLogins(0);
        u.setLockedUntil(null);
        return new LoginResult(LoginStatus.OK, users.save(u), 0);
    }
}
