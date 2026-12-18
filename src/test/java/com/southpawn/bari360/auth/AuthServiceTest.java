package com.southpawn.bari360.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.config.StaffRoles;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class AuthServiceTest {
    static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");
    UserRepository users = mock(UserRepository.class);
    BCryptPasswordEncoder encoder = new BCryptPasswordEncoder(4);
    StaffRoles staff = new StaffRoles("01911111111", "01922222222");
    AuthService service = new AuthService(users, encoder, staff, Clock.fixed(NOW, ZoneOffset.UTC));
    User stored;

    @BeforeEach
    void repo() {
        when(users.save(any(User.class))).thenAnswer(i -> stored = i.getArgument(0));
        when(users.findByPhone(anyString())).thenAnswer(i -> Optional.ofNullable(stored)
                .filter(u -> u.getPhone().equals(i.getArgument(0))));
    }

    @Test
    void signUpStoresABcryptHashNeverThePin() {
        var r = service.register("01712345678", "123456", Role.LANDLORD, " Rahim ");
        assertEquals(AuthService.SignUpStatus.OK, r.status());
        assertEquals("8801712345678", stored.getPhone());
        assertEquals("Rahim", stored.getName());
        assertTrue(stored.getPinHash().startsWith("$2"));
        assertFalse(stored.getPinHash().contains("123456"));
    }

    @Test
    void signUpAcceptsTheThreeSelfServiceRolesOnly() {
        for (Role ok : new Role[]{Role.LANDLORD, Role.TENANT, Role.TECHNICIAN}) {
            stored = null;
            assertEquals(AuthService.SignUpStatus.OK, service.register("01712345678", "123456", ok, null).status());
            assertEquals(ok, stored.getRole());
        }
        stored = null;
        for (Role bad : new Role[]{Role.ADMIN, Role.INSPECTOR, null}) {
            assertEquals(AuthService.SignUpStatus.BAD_ROLE, service.register("01712345679", "123456", bad, null).status());
        }
    }

    @Test
    void signUpRejectsBadInputTakenAndStaffNumbers() {
        assertEquals(AuthService.SignUpStatus.BAD_PHONE, service.register("12345", "123456", Role.TENANT, null).status());
        for (String pin : new String[]{"12345", "1234567", "abcdef", null}) {
            assertEquals(AuthService.SignUpStatus.BAD_PIN, service.register("01712345678", pin, Role.TENANT, null).status());
        }
        assertEquals(AuthService.SignUpStatus.RESERVED, service.register("01911111111", "123456", Role.TENANT, null).status());
        assertEquals(AuthService.SignUpStatus.RESERVED, service.register("01922222222", "123456", Role.TENANT, null).status());
        service.register("01712345678", "123456", Role.TENANT, null);
        assertEquals(AuthService.SignUpStatus.TAKEN, service.register("8801712345678", "654321", Role.LANDLORD, null).status());
    }

    @Test
    void rightPinSignsInAndClearsFailures() {
        service.register("01712345678", "123456", Role.TENANT, null);
        stored.setFailedLogins(3);
        var r = service.login("01712345678", "123456");
        assertEquals(AuthService.LoginStatus.OK, r.status());
        assertEquals(0, stored.getFailedLogins());
    }

    @Test
    void wrongPinOrUnknownPhoneGetTheSameAnswer() {
        service.register("01712345678", "123456", Role.TENANT, null);
        assertEquals(AuthService.LoginStatus.BAD_CREDENTIALS, service.login("01712345678", "000000").status());
        assertEquals(AuthService.LoginStatus.BAD_CREDENTIALS, service.login("01799999999", "123456").status());
        assertEquals(AuthService.LoginStatus.BAD_CREDENTIALS, service.login("garbage", "123456").status());
    }

    @Test
    void fiveWrongPinsLockTheAccountFor15MinutesEvenForTheRightPin() {
        service.register("01712345678", "123456", Role.TENANT, null);
        for (int i = 0; i < 4; i++) assertEquals(AuthService.LoginStatus.BAD_CREDENTIALS, service.login("01712345678", "000000").status());
        var fifth = service.login("01712345678", "000000");
        assertEquals(AuthService.LoginStatus.LOCKED, fifth.status());
        assertEquals(15, fifth.minutesLeft());
        assertEquals(NOW.plusSeconds(15 * 60), stored.getLockedUntil());
        assertEquals(AuthService.LoginStatus.LOCKED, service.login("01712345678", "123456").status());
    }

    @Test
    void theLockEndsAfter15Minutes() {
        service.register("01712345678", "123456", Role.TENANT, null);
        stored.setLockedUntil(NOW.minusSeconds(1));
        assertEquals(AuthService.LoginStatus.OK, service.login("01712345678", "123456").status());
        assertNull(stored.getLockedUntil());
    }

    @Test
    void anAccountWithoutAPinCannotSignIn() {
        service.register("01712345678", "123456", Role.TENANT, null);
        stored.setPinHash(null);
        assertEquals(AuthService.LoginStatus.BAD_CREDENTIALS, service.login("01712345678", "123456").status());
    }
}
