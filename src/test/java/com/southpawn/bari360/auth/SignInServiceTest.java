package com.southpawn.bari360.auth;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SmsKind;
import com.southpawn.bari360.applink.SmsSender;
import com.southpawn.bari360.config.StaffRoles;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class SignInServiceTest {

    static final String PHONE = "8801712345678";
    static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    SignInCodeRepository codes = mock(SignInCodeRepository.class);
    UserRepository users = mock(UserRepository.class);
    SmsSender sms = mock(SmsSender.class);
    SignInCodeLog codeLog = mock(SignInCodeLog.class);
    SignInService service;

    @BeforeEach
    void setUp() {
        service = serviceAt(NOW);
        when(sms.send(anyString(), anyString(), any())).thenReturn(true);
        when(users.save(any(User.class))).thenAnswer(i -> i.getArgument(0));
    }

    SignInService serviceAt(Instant now) {
        return new SignInService(codes, users, sms, codeLog, Clock.fixed(now, ZoneOffset.UTC), StaffRoles.none());
    }

    /** Issues a code and returns the plain 6 digits that were texted. */
    String issueCode(SignInCode[] saved) {
        when(codes.findById(PHONE)).thenReturn(Optional.empty());
        when(codes.save(any(SignInCode.class))).thenAnswer(i -> saved[0] = i.getArgument(0));
        assertEquals(SignInService.Result.SENT, service.requestCode("01712345678"));
        var text = ArgumentCaptor.forClass(String.class);
        verify(sms).send(eq(PHONE), text.capture(), eq(SmsKind.SIGN_IN));
        Matcher m = Pattern.compile("\\b(\\d{6})\\b").matcher(text.getValue());
        assertTrue(m.find());
        return m.group(1);
    }

    @Test
    void normalizeAcceptsLocalInternationalAndPlus() {
        assertEquals(PHONE, SignInService.normalize("01712345678"));
        assertEquals(PHONE, SignInService.normalize("8801712345678"));
        assertEquals(PHONE, SignInService.normalize("+880 1712-345678"));
        assertNull(SignInService.normalize("12345"));
        assertNull(SignInService.normalize(null));
    }

    @Test
    void badPhoneSendsNothing() {
        assertEquals(SignInService.Result.BAD_PHONE, service.requestCode("123"));
        verifyNoInteractions(sms, codeLog);
    }

    @Test
    void requestStoresOnlyAHashLogsAndTextsTheCode() {
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        assertNotEquals(code, saved[0].getCodeHash());
        assertEquals(NOW.plus(Duration.ofMinutes(5)), saved[0].getExpiresAt());
        verify(codeLog).issued(PHONE, code);
    }

    @Test
    void failedSmsDeletesTheCode() {
        when(codes.findById(PHONE)).thenReturn(Optional.empty());
        when(codes.save(any(SignInCode.class))).thenAnswer(i -> i.getArgument(0));
        when(sms.send(anyString(), anyString(), any())).thenReturn(false);
        assertEquals(SignInService.Result.SEND_FAILED, service.requestCode(PHONE));
        verify(codes).delete(any(SignInCode.class));
    }

    @Test
    void secondRequestWithin30SecondsIsRefused() {
        var existing = new SignInCode();
        existing.setExpiresAt(NOW.plus(Duration.ofMinutes(5)).minusSeconds(5)); // issued 5s ago
        when(codes.findById(PHONE)).thenReturn(Optional.of(existing));
        assertEquals(SignInService.Result.TOO_SOON, service.requestCode(PHONE));
        verifyNoInteractions(sms);
    }

    @Test
    void rightCodeCreatesVerifiedUserWithRequestedRoleAndConsumesCode() {
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));
        when(users.findByPhone(PHONE)).thenReturn(Optional.empty());

        var user = service.verifyCode(PHONE, code, Role.LANDLORD);

        assertTrue(user.isPresent());
        assertEquals(Role.LANDLORD, user.get().getRole());
        assertTrue(user.get().isVerified());
        verify(codes).delete(saved[0]);
    }

    @Test
    void existingUserKeepsTheirRole() {
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));
        var existing = new User();
        existing.setPhone(PHONE);
        existing.setRole(Role.TENANT);
        when(users.findByPhone(PHONE)).thenReturn(Optional.of(existing));

        assertEquals(Role.TENANT, service.verifyCode(PHONE, code, Role.LANDLORD).orElseThrow().getRole());
    }

    SignInService withStaff(String admins, String inspectors) {
        return new SignInService(codes, users, sms, codeLog, Clock.fixed(NOW, ZoneOffset.UTC), new StaffRoles(admins, inspectors));
    }

    @Test
    void aConfiguredAdminPhoneBecomesAdminEvenAsAnExistingTenant() {
        service = withStaff("01712345678", "");
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));
        var existing = new User();
        existing.setPhone(PHONE);
        existing.setRole(Role.TENANT);
        when(users.findByPhone(PHONE)).thenReturn(Optional.of(existing));

        assertEquals(Role.ADMIN, service.verifyCode(PHONE, code, Role.TENANT).orElseThrow().getRole());
    }

    @Test
    void aConfiguredInspectorPhoneBecomesInspectorWhenNew() {
        service = withStaff("", "8801712345678");
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));
        when(users.findByPhone(PHONE)).thenReturn(Optional.empty());

        assertEquals(Role.INSPECTOR, service.verifyCode(PHONE, code, Role.LANDLORD).orElseThrow().getRole());
    }

    @Test
    void anAdminNotOnTheListKeepsTheRoleTheySeedingGaveThem() {
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));
        var admin = new User();
        admin.setPhone(PHONE);
        admin.setRole(Role.ADMIN);
        when(users.findByPhone(PHONE)).thenReturn(Optional.of(admin));

        assertEquals(Role.ADMIN, service.verifyCode(PHONE, code, Role.TENANT).orElseThrow().getRole());
    }

    @Test
    void wrongCodeCountsAnAttemptAndKeepsTheCode() {
        var saved = new SignInCode[1];
        issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));

        assertTrue(service.verifyCode(PHONE, "000000", Role.TENANT).isEmpty());
        assertEquals(1, saved[0].getAttempts());
        verify(codes, never()).delete(any(SignInCode.class));
        verify(users, never()).save(any(User.class));
    }

    @Test
    void expiredCodeIsDeletedAndRejected() {
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));

        var later = serviceAt(NOW.plus(Duration.ofMinutes(6)));
        assertTrue(later.verifyCode(PHONE, code, Role.TENANT).isEmpty());
        verify(codes).delete(saved[0]);
    }

    @Test
    void afterFiveAttemptsEvenTheRightCodeIsRejected() {
        var saved = new SignInCode[1];
        String code = issueCode(saved);
        saved[0].setAttempts(SignInService.MAX_ATTEMPTS);
        when(codes.findById(PHONE)).thenReturn(Optional.of(saved[0]));

        assertTrue(service.verifyCode(PHONE, code, Role.TENANT).isEmpty());
        verify(codes).delete(saved[0]);
    }

    @Test
    void unknownPhoneOrMissingCodeIsRejected() {
        when(codes.findById(PHONE)).thenReturn(Optional.empty());
        assertTrue(service.verifyCode(PHONE, "123456", Role.TENANT).isEmpty());
        assertTrue(service.verifyCode("bad", "123456", Role.TENANT).isEmpty());
        assertTrue(service.verifyCode(PHONE, null, Role.TENANT).isEmpty());
    }
}
