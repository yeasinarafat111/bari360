package com.southpawn.bari360.applink;

import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.config.AlertsProperties;
import com.southpawn.bari360.notify.Notifier;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.ZoneId;

/**
 * Optional free SMS alerts for tenants and technicians, through a second Applink app (APPLINK_ALERTS_APP_ID).
 * Same shape as the landlord plan but free: consent, OTP of the alerts app, then the opaque alerts subscriberId is
 * stored on the user and in the mirror (appKey ALERTS). Disabled (every call returns DISABLED) when not configured.
 */
@Service
public class AlertsService {
    public static final String CONSENT_TEXT = "I agree to get free Bari360 alerts by SMS";
    static final Duration OTP_TTL = Duration.ofMinutes(5);
    static final Duration RESEND_GAP = Duration.ofSeconds(60);
    static final int MAX_ATTEMPTS = 5;
    static final ZoneId DHAKA = ZoneId.of("Asia/Dhaka");

    public enum StartResult { OTP_SENT, ALREADY_ON, TOO_SOON, CONSENT_REQUIRED, FAILED, DISABLED }
    public enum VerifyResult { ACTIVATED, WRONG_OTP, TOO_MANY_ATTEMPTS, EXPIRED, FAILED, DISABLED }

    private final SubscriptionRepository subscriptions;
    private final UserRepository users;
    private final ObjectProvider<ApplinkClient> client;
    private final AlertsProperties props;
    private final Notifier notifier;
    private final Clock clock;

    public AlertsService(SubscriptionRepository subscriptions, UserRepository users,
                         @Qualifier("alertsApplinkClient") ObjectProvider<ApplinkClient> client,
                         AlertsProperties props, Notifier notifier, Clock clock) {
        this.subscriptions = subscriptions;
        this.users = users;
        this.client = client;
        this.props = props;
        this.notifier = notifier;
        this.clock = clock;
    }

    public boolean enabled() {
        return props.enabled() && client.getIfAvailable() != null;
    }

    @Transactional(readOnly = true)
    public boolean isOn(Long userId) {
        return subscriptions.findById(userId)
                .filter(s -> "ALERTS".equals(s.getAppKey()) && SubscriptionService.usable(s.getStatus())).isPresent();
    }

    @Transactional
    public StartResult start(Long userId, String phone, boolean consent) {
        if (!enabled()) return StartResult.DISABLED;
        if (!consent) return StartResult.CONSENT_REQUIRED;
        if (isOn(userId)) return StartResult.ALREADY_ON;
        var sub = subscriptions.findById(userId).orElseGet(() -> {
            var s = new Subscription();
            s.setLandlordId(userId);
            s.setAppKey("ALERTS");
            return s;
        });
        var now = clock.instant();
        if (sub.getOtpReferenceNo() != null && sub.getOtpRequestedAt() != null
                && now.isBefore(sub.getOtpRequestedAt().plus(RESEND_GAP))) return StartResult.TOO_SOON;
        var otp = client.getIfAvailable().requestOtp(phone);
        if (!otp.ok()) return StartResult.FAILED;
        sub.setAppKey("ALERTS");
        sub.setConsentText(CONSENT_TEXT);
        sub.setConsentAt(now.atZone(DHAKA).toLocalDateTime());
        sub.setConsentPhone(phone);
        sub.setOtpReferenceNo(otp.referenceNo());
        sub.setOtpRequestedAt(now);
        sub.setOtpAttempts(0);
        subscriptions.save(sub);
        return StartResult.OTP_SENT;
    }

    @Transactional
    public VerifyResult verify(Long userId, String phone, String otp) {
        if (!enabled()) return VerifyResult.DISABLED;
        var sub = subscriptions.findById(userId).filter(s -> "ALERTS".equals(s.getAppKey())).orElse(null);
        if (sub == null || sub.getOtpReferenceNo() == null || sub.getOtpRequestedAt() == null) return VerifyResult.EXPIRED;
        if (clock.instant().isAfter(sub.getOtpRequestedAt().plus(OTP_TTL))) return expire(sub);
        var result = client.getIfAvailable().verifyOtp(sub.getOtpReferenceNo(), otp);
        switch (result.statusCode()) {
            case ApplinkCodes.OK -> {
                String status = result.subscriptionStatus() == null || result.subscriptionStatus().isBlank()
                        ? "REGISTERED" : result.subscriptionStatus();
                sub.setStatus(status);
                sub.setStatusUpdatedAt(clock.instant());
                sub.setLastConfirmedAt(clock.instant());
                if (result.subscriberId() != null && !result.subscriberId().isBlank()) {
                    sub.setSubscriberId(result.subscriberId());
                    users.findById(userId).ifPresent(u -> {
                        u.setAlertsSubscriberId(result.subscriberId());
                        users.save(u);
                    });
                }
                sub.setOtpReferenceNo(null);
                sub.setOtpRequestedAt(null);
                sub.setOtpAttempts(0);
                subscriptions.save(sub);
                notifier.notify(phone, MessageTemplates.alertsActive(), "/notifications");
                return VerifyResult.ACTIVATED;
            }
            case ApplinkCodes.WRONG_OTP -> {
                sub.setOtpAttempts(sub.getOtpAttempts() + 1);
                if (sub.getOtpAttempts() >= MAX_ATTEMPTS) {
                    sub.setOtpReferenceNo(null);
                    sub.setOtpRequestedAt(null);
                    subscriptions.save(sub);
                    return VerifyResult.TOO_MANY_ATTEMPTS;
                }
                subscriptions.save(sub);
                return VerifyResult.WRONG_OTP;
            }
            case ApplinkCodes.OTP_EXPIRED -> {
                return expire(sub);
            }
            default -> {
                return VerifyResult.FAILED; // keep the reference: the next verify reuses it
            }
        }
    }

    private VerifyResult expire(Subscription sub) {
        sub.setOtpReferenceNo(null);
        sub.setOtpRequestedAt(null);
        subscriptions.save(sub);
        return VerifyResult.EXPIRED;
    }
}
