package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.SmsCallback;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import java.util.Map;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Inbound Applink webhooks. Thin on purpose: hand the body to ApplinkCallbackService and always answer
 * {"statusCode":"S1000","statusDetail":"Success"}. Bad, repeated or malformed bodies are discarded in the
 * service or by CallbackExceptionAdvice; Applink must never be told to retry them.
 */
@RestController
public class ApplinkCallbackController {

    static final Map<String, String> ACK = Map.of("statusCode", ApplinkCodes.OK, "statusDetail", "Success");

    private final ApplinkCallbackService callbacks;

    public ApplinkCallbackController(ApplinkCallbackService callbacks) {
        this.callbacks = callbacks;
    }

    @PostMapping("/sms/report")
    public ResponseEntity<Map<String, String>> smsReport(@RequestBody(required = false) SmsCallback body) {
        callbacks.smsReport(body);
        return ResponseEntity.ok(ACK);
    }

    @PostMapping("/sms/receive")
    public ResponseEntity<Map<String, String>> smsReceive(@RequestBody(required = false) SmsReceive body) {
        callbacks.smsReceive(body);
        return ResponseEntity.ok(ACK);
    }

    @PostMapping("/subscription/notify")
    public ResponseEntity<Map<String, String>> subscriptionNotify(@RequestBody(required = false) SubscriptionNotification body) {
        callbacks.subscriptionNotify(body);
        return ResponseEntity.ok(ACK);
    }
}
