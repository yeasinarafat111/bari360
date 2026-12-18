package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.SubscriptionService.StartResult;
import com.southpawn.bari360.applink.SubscriptionService.VerifyResult;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class SubscriptionServiceTest {

    static final Long ID = 5L;
    static final String PHONE = "8801712345678";
    static final Instant NOW = Instant.parse("2026-12-15T10:00:00Z");

    SubscriptionRepository repo = mock(SubscriptionRepository.class);
    ApplinkClient applink = mock(ApplinkClient.class);
    com.southpawn.bari360.notify.Notifier sms = mock(com.southpawn.bari360.notify.Notifier.class);
    com.southpawn.bari360.auth.UserRepository users = mock(com.southpawn.bari360.auth.UserRepository.class);
    SubscriptionService service = serviceAt(NOW);
    Subscription row;

    SubscriptionService serviceAt(Instant now) {
        return new SubscriptionService(repo, applink, sms, users, Clock.fixed(now, ZoneOffset.UTC));
    }

    @BeforeEach
    void emptyRepo() {
        when(repo.findById(ID)).thenAnswer(i -> Optional.ofNullable(row));
        when(repo.save(any(Subscription.class))).thenAnswer(i -> row = i.getArgument(0));
        when(sms.notify(anyString(), anyString())).thenReturn(true);
    }

    Subscription pending(Instant requestedAt) {
        var s = new Subscription();
        s.setSubscriberId(PHONE);
        s.setLandlordId(ID);
        s.setOtpReferenceNo("REF1");
        s.setOtpRequestedAt(requestedAt);
        return row = s;
    }

    // ---- start ----

    @Test
    void startRequestsAnOtpAndKeepsTheReferenceServerSide() {
        when(applink.requestOtp(PHONE)).thenReturn(new OtpRequestResult("S1000", "REF1"));
        assertEquals(StartResult.OTP_SENT, service.startPlan(ID, PHONE, true));
        assertEquals("REF1", row.getOtpReferenceNo());
        assertEquals(NOW, row.getOtpRequestedAt());
        assertEquals(0, row.getOtpAttempts());
    }

    @Test
    void startWithoutConsentNeverRequestsAnOtpAndStoresNothing() {
        assertEquals(StartResult.CONSENT_REQUIRED, service.startPlan(ID, PHONE, false));
        verify(applink, never()).requestOtp(anyString());
        verify(repo, never()).save(any());
    }

    @Test
    void startStoresTheConsentEvidenceInDhakaTime() {
        when(applink.requestOtp(PHONE)).thenReturn(new OtpRequestResult("S1000", "REF1"));
        service.startPlan(ID, PHONE, true);
        assertEquals("I agree to be charged BDT 3 per day from my mobile balance", row.getConsentText());
        assertEquals(PHONE, row.getConsentPhone());
        assertEquals(java.time.LocalDateTime.of(2026, 12, 15, 16, 0), row.getConsentAt()); // 10:00Z = 16:00 Dhaka
    }

    @Test
    void startFailureLeavesNothingPending() {
        when(applink.requestOtp(PHONE)).thenReturn(new OtpRequestResult("E1603", null));
        assertEquals(StartResult.FAILED, service.startPlan(ID, PHONE, true));
        verify(repo, never()).save(any(Subscription.class));
    }

    @Test
    void startIsRefusedWhileAFreshOtpIsPendingAndWhenAlreadyActive() {
        pending(NOW.minusSeconds(10));
        assertEquals(StartResult.TOO_SOON, service.startPlan(ID, PHONE, true));
        verify(applink, never()).requestOtp(anyString());

        row.setStatus("REGISTERED");
        assertEquals(StartResult.ALREADY_ACTIVE, service.startPlan(ID, PHONE, true));
        verify(applink, never()).requestOtp(anyString());
    }

    @Test
    void startAgainIsAllowedAfterTheResendGap() {
        pending(NOW.minus(Duration.ofSeconds(61)));
        when(applink.requestOtp(PHONE)).thenReturn(new OtpRequestResult("S1000", "REF2"));
        assertEquals(StartResult.OTP_SENT, service.startPlan(ID, PHONE, true));
        assertEquals("REF2", row.getOtpReferenceNo());
    }

    // ---- verify ----

    @Test
    void successActivatesTextsAndClearsTheOtp() {
        pending(NOW.minusSeconds(30));
        when(applink.verifyOtp("REF1", "123456")).thenReturn(new OtpVerifyResult("S1000", "REGISTERED", "tel:Zm9v+/=:banglalink"));

        assertEquals(VerifyResult.ACTIVATED, service.verifyOtp(ID, PHONE, "123456"));
        assertEquals("tel:Zm9v+/=:banglalink", row.getSubscriberId()); // the opaque id, stored exactly as given
        assertEquals("REGISTERED", row.getStatus());
        assertNull(row.getOtpReferenceNo());
        verify(sms).notify(PHONE, "Your Bari360 landlord plan is active.", "/plan");
        assertEquals(NOW, row.getLastConfirmedAt());
    }

    @Test
    void initialStatusIsPendingAndSendsNoSms() {
        pending(NOW.minusSeconds(30));
        when(applink.verifyOtp("REF1", "123456")).thenReturn(new OtpVerifyResult("S1000", "INITIAL"));

        assertEquals(VerifyResult.PENDING, service.verifyOtp(ID, PHONE, "123456"));
        assertEquals("INITIAL", row.getStatus());
        verifyNoInteractions(sms);
    }

    @Test
    void wrongOtpKeepsTheReferenceAndNeverRequestsANewOtp() {
        pending(NOW.minusSeconds(30));
        when(applink.verifyOtp("REF1", "000000")).thenReturn(new OtpVerifyResult("E1850", null));

        assertEquals(VerifyResult.WRONG_OTP, service.verifyOtp(ID, PHONE, "000000"));
        assertEquals("REF1", row.getOtpReferenceNo());
        assertEquals(1, row.getOtpAttempts());
        verify(applink, never()).requestOtp(anyString());
    }

    @Test
    void fifthWrongOtpClearsTheReference() {
        pending(NOW.minusSeconds(30)).setOtpAttempts(SubscriptionService.MAX_ATTEMPTS - 1);
        when(applink.verifyOtp("REF1", "000000")).thenReturn(new OtpVerifyResult("E1850", null));

        assertEquals(VerifyResult.TOO_MANY_ATTEMPTS, service.verifyOtp(ID, PHONE, "000000"));
        assertNull(row.getOtpReferenceNo());
    }

    @Test
    void applinkReportingExpiryClearsTheReference() {
        pending(NOW.minusSeconds(30));
        when(applink.verifyOtp("REF1", "123456")).thenReturn(new OtpVerifyResult("E1851", null));

        assertEquals(VerifyResult.EXPIRED, service.verifyOtp(ID, PHONE, "123456"));
        assertNull(row.getOtpReferenceNo());
        verify(applink, never()).requestOtp(anyString());
    }

    @Test
    void ourOwnFiveMinuteExpiryDoesNotEvenCallApplink() {
        pending(NOW.minus(Duration.ofMinutes(6)));
        assertEquals(VerifyResult.EXPIRED, service.verifyOtp(ID, PHONE, "123456"));
        verify(applink, never()).verifyOtp(anyString(), anyString());
    }

    @Test
    void nothingPendingCountsAsExpired() {
        assertEquals(VerifyResult.EXPIRED, service.verifyOtp(ID, PHONE, "123456"));
        verifyNoInteractions(applink);
    }

    @Test
    void otherFailuresKeepTheReferenceSoVerifyCanBeRetriedWithIt() {
        pending(NOW.minusSeconds(30));
        when(applink.verifyOtp("REF1", "123456")).thenReturn(new OtpVerifyResult("E_CLIENT", null));

        assertEquals(VerifyResult.FAILED, service.verifyOtp(ID, PHONE, "123456"));
        assertEquals("REF1", row.getOtpReferenceNo());
        verify(applink, never()).requestOtp(anyString());
    }

    // ---- view ----

    @Test
    void viewReflectsThePlanState() {
        assertEquals("No plan yet", service.view(ID).label());

        pending(NOW.minusSeconds(30));
        assertTrue(service.view(ID).otpPending());

        row.setStatus("REGISTERED");
        row.setOtpReferenceNo(null);
        assertTrue(service.view(ID).active());
        assertEquals("success", service.view(ID).variant());

        row.setStatus("TEMPORARY_BLOCKED");
        assertTrue(service.view(ID).blocked());
        assertEquals("danger", service.view(ID).variant());

        row.setStatus("REG_PENDING");
        assertEquals("Activating", service.view(ID).label());
    }

    @Test
    void anExpiredPendingOtpIsNotShownAsPending() {
        pending(NOW.minus(Duration.ofMinutes(6)));
        assertFalse(service.view(ID).otpPending());
    }

    // ---- stop ----

    @Test
    void stopPlanUnsubscribesAndMarksTheMirrorUnregistered() {
        pending(NOW.minusSeconds(30)).setStatus("REGISTERED");
        when(applink.unsubscribe(PHONE)).thenReturn(new SubscriptionActionResult("S1000", "UNREGISTERED."));

        assertEquals(SubscriptionService.StopResult.STOPPED, service.stopPlan(ID));
        assertEquals("UNREGISTERED", row.getStatus());
        assertEquals(NOW, row.getStatusUpdatedAt());
        assertEquals(NOW, row.getLastConfirmedAt());
        assertNull(row.getOtpReferenceNo());
    }

    @Test
    void stopPlanWithoutABindingDoesNothing() {
        row = null; // never bound: there is no subscriberId to unsubscribe, so nothing is sent to Applink
        assertEquals(SubscriptionService.StopResult.FAILED, service.stopPlan(ID));
        verifyNoInteractions(applink);
    }

    @Test
    void aFailedOrUnconfirmedUnsubscribeLeavesTheMirrorAlone() {
        pending(NOW.minusSeconds(30)).setStatus("REGISTERED");
        when(applink.unsubscribe(PHONE)).thenReturn(new SubscriptionActionResult("E_CLIENT", null));
        assertEquals(SubscriptionService.StopResult.FAILED, service.stopPlan(ID));
        when(applink.unsubscribe(PHONE)).thenReturn(new SubscriptionActionResult("S1000", "REGISTERED"));
        assertEquals(SubscriptionService.StopResult.FAILED, service.stopPlan(ID));
        assertEquals("REGISTERED", row.getStatus());
    }

    @Test
    void theStopButtonConfirmsBySmsAsAReplyAndOnlyWhenItWorked() {
        pending(NOW.minusSeconds(30)).setStatus("REGISTERED");
        when(applink.unsubscribe(PHONE)).thenReturn(new SubscriptionActionResult("S1000", "UNREGISTERED"));
        service.stopPlanAndConfirm(ID, PHONE);
        verify(sms).notify(PHONE, MessageTemplates.planStopped(), "/plan");

        reset(sms);
        when(applink.unsubscribe(PHONE)).thenReturn(new SubscriptionActionResult("E1313", null));
        service.stopPlanAndConfirm(ID, PHONE);
        verifyNoInteractions(sms);
    }
}
