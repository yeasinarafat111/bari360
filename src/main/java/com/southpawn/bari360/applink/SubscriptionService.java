package com.southpawn.bari360.applink;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.Set;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * The landlord plan (Applink Subscription, BDT 3/day), activated by Applink OTP.
 * The OTP reference stays server-side. A failed verify is retried with the SAME reference;
 * a new OTP is only requested when the landlord starts the plan again.
 */
@Service
public class SubscriptionService {

    static final Duration OTP_TTL = Duration.ofMinutes(5);
    static final Duration RESEND_GAP = Duration.ofSeconds(60);
    static final int MAX_ATTEMPTS = 5;
    static final Set<String> USABLE = Set.of("REGISTERED", "TRIAL");
    private static final Logger log = LoggerFactory.getLogger(SubscriptionService.class);

    public enum StartResult { OTP_SENT, ALREADY_ACTIVE, TOO_SOON, FAILED }

    public enum VerifyResult { ACTIVATED, PENDING, WRONG_OTP, TOO_MANY_ATTEMPTS, EXPIRED, FAILED }

    private final SubscriptionRepository subscriptions;
    private final ApplinkClient applink;
    private final SmsSender sms;
    private final PlanAccessService access;
    private final Clock clock;

    public SubscriptionService(SubscriptionRepository subscriptions, ApplinkClient applink, SmsSender sms,
                               PlanAccessService access, Clock clock) {
        this.subscriptions = subscriptions;
        this.applink = applink;
        this.sms = sms;
        this.access = access;
        this.clock = clock;
    }

    @Transactional
    public StartResult startPlan(Long landlordId, String phone) {
        var sub = subscriptions.findById(landlordId).orElseGet(() -> blank(landlordId, phone));
        if (usable(sub.getStatus())) return StartResult.ALREADY_ACTIVE;
        Instant now = clock.instant();
        if (sub.getOtpReferenceNo() != null && sub.getOtpRequestedAt() != null
                && now.isBefore(sub.getOtpRequestedAt().plus(RESEND_GAP))) return StartResult.TOO_SOON;

        var otp = applink.requestOtp(phone);
        if (!otp.ok()) return StartResult.FAILED;

        sub.setSubscriberId(phone);
        sub.setOtpReferenceNo(otp.referenceNo());
        sub.setOtpRequestedAt(now);
        sub.setOtpAttempts(0);
        subscriptions.save(sub);
        return StartResult.OTP_SENT;
    }

    @Transactional
    public VerifyResult verifyOtp(Long landlordId, String phone, String otp) {
        var sub = subscriptions.findById(landlordId).orElse(null);
        if (sub == null || sub.getOtpReferenceNo() == null || sub.getOtpRequestedAt() == null) return VerifyResult.EXPIRED;
        if (clock.instant().isAfter(sub.getOtpRequestedAt().plus(OTP_TTL))) return expire(sub);

        var result = applink.verifyOtp(sub.getOtpReferenceNo(), otp);
        switch (result.statusCode()) {
            case ApplinkCodes.OK:
                return activate(sub, phone, result.subscriptionStatus());
            case ApplinkCodes.WRONG_OTP:
                sub.setOtpAttempts(sub.getOtpAttempts() + 1);
                if (sub.getOtpAttempts() >= MAX_ATTEMPTS) {
                    clearOtp(sub);
                    subscriptions.save(sub);
                    return VerifyResult.TOO_MANY_ATTEMPTS;
                }
                subscriptions.save(sub);
                return VerifyResult.WRONG_OTP;
            case ApplinkCodes.OTP_EXPIRED:
                return expire(sub);
            default:
                return VerifyResult.FAILED; // keep the reference: the next verify reuses it
        }
    }

    @Transactional(readOnly = true)
    public PlanView view(Long landlordId) {
        var sub = subscriptions.findById(landlordId).orElse(null);
        String status = sub == null ? null : sub.getStatus();
        boolean pending = sub != null && sub.getOtpReferenceNo() != null && sub.getOtpRequestedAt() != null
                && !clock.instant().isAfter(sub.getOtpRequestedAt().plus(OTP_TTL));
        if (usable(status)) return new PlanView(status, "Plan active", "success", true, false);
        if ("TEMPORARY_BLOCKED".equals(status)) return new PlanView(status, "Balance low", "danger", false, false);
        if (pending) return new PlanView(status, "Waiting for your code", "pending", false, true);
        if (status != null) return new PlanView(status, "Activating", "pending", false, false);
        return new PlanView(null, "No plan yet", "pending", false, false);
    }

    /** The mirrored status (fed by OTP verify and Applink notifications), if any. */
    @Transactional(readOnly = true)
    public Optional<String> mirroredStatus(Long landlordId) {
        return subscriptions.findById(landlordId).map(Subscription::getStatus);
    }

    static boolean usable(String status) {
        return status != null && USABLE.contains(status);
    }

    private VerifyResult activate(Subscription sub, String phone, String reportedStatus) {
        String status = reportedStatus == null || reportedStatus.isBlank() ? "REGISTERED" : reportedStatus;
        sub.setStatus(status);
        sub.setStatusUpdatedAt(clock.instant());
        clearOtp(sub);
        subscriptions.save(sub);
        access.invalidate(phone);
        if (!usable(status)) return VerifyResult.PENDING; // e.g. INITIAL: wait for the notification
        if (!sms.send(phone, MessageTemplates.planActive())) log.warn("plan-active SMS was not accepted");
        return VerifyResult.ACTIVATED;
    }

    private VerifyResult expire(Subscription sub) {
        clearOtp(sub);
        subscriptions.save(sub);
        return VerifyResult.EXPIRED;
    }

    private static void clearOtp(Subscription sub) {
        sub.setOtpReferenceNo(null);
        sub.setOtpRequestedAt(null);
        sub.setOtpAttempts(0);
    }

    private static Subscription blank(Long landlordId, String phone) {
        var s = new Subscription();
        s.setLandlordId(landlordId);
        s.setSubscriberId(phone);
        return s;
    }
}
