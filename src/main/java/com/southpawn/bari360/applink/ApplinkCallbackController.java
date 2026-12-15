package com.southpawn.bari360.applink;

import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.bind.annotation.*;

/** Inbound Applink webhooks. Log status only; never the body (subscription notify carries the password). */
@RestController
public class ApplinkCallbackController {

    private static final Logger log = LoggerFactory.getLogger(ApplinkCallbackController.class);
    private static final Map<String, String> ACK = Map.of("statusCode", "S1000", "statusDetail", "Success");

    @PostMapping("/sms/report")
    public Map<String, String> smsReport(@RequestBody(required = false) Map<String, Object> body) {
        log.info("sms/report deliveryStatus={}", pick(body, "deliveryStatus"));
        return ACK;
    }

    @PostMapping("/sms/receive")
    public Map<String, String> smsReceive(@RequestBody(required = false) Map<String, Object> body) {
        log.info("sms/receive received");
        return ACK;
    }

    @PostMapping("/subscription/notify")
    public Map<String, String> subscriptionNotify(@RequestBody(required = false) Map<String, Object> body) {
        log.info("subscription/notify status={}", pick(body, "status"));
        return ACK;
    }

    private static String pick(Map<String, Object> body, String key) {
        Object v = body == null ? null : body.get(key);
        return v == null ? "unknown" : String.valueOf(v).replaceAll("[^A-Za-z0-9_ -]", "");
    }
}
