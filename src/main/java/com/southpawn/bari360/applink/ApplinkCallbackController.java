package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.SmsCallback;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.sms.SmsCommandService;
import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/** Inbound Applink webhooks. Thin: authenticate, delegate, log status only (never a body; notify carries the password). */
@RestController
public class ApplinkCallbackController {

    private static final Logger log = LoggerFactory.getLogger(ApplinkCallbackController.class);
    private static final Map<String, String> ACK = Map.of("statusCode", ApplinkCodes.OK, "statusDetail", "Success");
    private static final Map<String, String> DENIED =
            Map.of("statusCode", ApplinkCodes.AUTH_FAILED, "statusDetail", "Authentication failed");

    private final CallbackAuthenticator auth;
    private final SubscriptionNotificationService notifications;
    private final SmsCommandService smsCommands;

    public ApplinkCallbackController(CallbackAuthenticator auth, SubscriptionNotificationService notifications,
                                     SmsCommandService smsCommands) {
        this.auth = auth;
        this.notifications = notifications;
        this.smsCommands = smsCommands;
    }

    @PostMapping("/sms/report")
    public ResponseEntity<Map<String, String>> smsReport(@RequestBody(required = false) SmsCallback body) {
        if (body != null && !auth.smsAllowed(body.applicationId())) return denied("sms/report");
        log.info("sms/report deliveryStatus={}", clean(body == null ? null : body.deliveryStatus()));
        return ResponseEntity.ok(ACK);
    }

    @PostMapping("/sms/receive")
    public ResponseEntity<Map<String, String>> smsReceive(@RequestBody(required = false) SmsReceive body) {
        if (body != null && !auth.smsAllowed(body.applicationId())) return denied("sms/receive");
        log.info("sms/receive received");
        if (body != null) smsCommands.handle(body);
        return ResponseEntity.ok(ACK);
    }

    @PostMapping("/subscription/notify")
    public ResponseEntity<Map<String, String>> subscriptionNotify(@RequestBody(required = false) SubscriptionNotification body) {
        if (body == null || !auth.notifyAllowed(body.applicationId(), body.password())) return denied("subscription/notify");
        boolean applied = notifications.apply(body);
        log.info("subscription/notify status={} applied={}", clean(body.status()), applied);
        return ResponseEntity.ok(ACK);
    }

    private ResponseEntity<Map<String, String>> denied(String endpoint) {
        log.warn("{} rejected: bad credentials", endpoint);
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(DENIED);
    }

    private static String clean(String v) {
        return v == null ? "unknown" : v.replaceAll("[^A-Za-z0-9_ -]", "");
    }
}
