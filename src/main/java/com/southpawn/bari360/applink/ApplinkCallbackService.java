package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.SmsCallback;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import com.southpawn.bari360.sms.SmsCommandService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * What happens to an inbound Applink callback. For each one: authenticate, validate the schema, drop a
 * duplicate, then act. A rejected or repeated callback is only logged; the controller acknowledges S1000
 * regardless, so Applink never retries a bad payload. Logs carry ids, statuses and masked numbers only:
 * never a body, never the password.
 */
@Service
public class ApplinkCallbackService {

    static final String REPORT = "sms-report";
    static final String RECEIVE = "sms-receive";
    static final String NOTIFY = "sub-notify";
    private static final Logger log = LoggerFactory.getLogger(ApplinkCallbackService.class);

    private final CallbackAuthenticator auth;
    private final CallbackDedupe dedupe;
    private final SubscriptionNotificationService notifications;
    private final SmsCommandService smsCommands;

    public ApplinkCallbackService(CallbackAuthenticator auth, CallbackDedupe dedupe,
                                  SubscriptionNotificationService notifications, SmsCommandService smsCommands) {
        this.auth = auth;
        this.dedupe = dedupe;
        this.notifications = notifications;
        this.smsCommands = smsCommands;
    }

    public void smsReport(SmsCallback b) {
        if (b == null || !auth.smsAllowed(b.applicationId())) { discard(REPORT, "wrong application or empty body"); return; }
        if (!CallbackPayloads.valid(b)) { discard(REPORT, "invalid payload"); return; }
        if (!dedupe.firstTime(REPORT, b.requestId() + ":" + b.deliveryStatus())) { duplicate(REPORT); return; }
        log.info("sms/report requestId={} deliveryStatus={} to={}", LogRedaction.plain(b.requestId()),
                LogRedaction.plain(b.deliveryStatus()), LogRedaction.msisdn(b.destinationAddress()));
    }

    public void smsReceive(SmsReceive b) {
        if (b == null || !auth.smsAllowed(b.applicationId())) { discard(RECEIVE, "wrong application or empty body"); return; }
        if (!CallbackPayloads.valid(b)) { discard(RECEIVE, "invalid payload"); return; }
        if (b.requestId() != null && !dedupe.firstTime(RECEIVE, b.requestId())) { duplicate(RECEIVE); return; }
        log.info("sms/receive requestId={} from={}", LogRedaction.plain(b.requestId()), LogRedaction.msisdn(b.sourceAddress()));
        smsCommands.handle(b);
    }

    public void subscriptionNotify(SubscriptionNotification b) {
        if (b == null || !auth.notifyAllowed(b.applicationId(), b.password())) { discard(NOTIFY, "bad credentials or empty body"); return; }
        if (!CallbackPayloads.valid(b)) { discard(NOTIFY, "invalid payload"); return; }
        if (!dedupe.firstTime(NOTIFY, b.subscriberId() + ":" + b.status() + ":" + b.timeStamp())) { duplicate(NOTIFY); return; }
        boolean applied = notifications.apply(b);
        log.info("subscription/notify status={} subscriber={} applied={}", LogRedaction.plain(b.status()),
                LogRedaction.msisdn(b.subscriberId()), applied);
    }

    private static void discard(String type, String reason) {
        log.warn("{} callback discarded: {}", type, reason);
    }

    private static void duplicate(String type) {
        log.info("{} callback ignored: already handled", type);
    }
}
