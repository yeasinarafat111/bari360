package com.southpawn.bari360.applink;

import com.southpawn.bari360.config.AlertsProperties;
import com.southpawn.bari360.config.AppProperties;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.stereotype.Component;

/** Decides whether an inbound Applink callback is genuine. Secrets are compared in constant time. */
@Component
public class CallbackAuthenticator {

    private final AppProperties props;
    private final AlertsProperties alerts;

    public CallbackAuthenticator(AppProperties props, AlertsProperties alerts) {
        this.props = props;
        this.alerts = alerts;
    }

    /** /subscription/notify carries the password, so both applicationId and password must match. */
    public boolean notifyAllowed(String applicationId, String password) {
        if (applicationId == null || password == null) return false;
        if (same(props.appId(), applicationId) && same(props.password(), password)) return true;
        return alerts.enabled() && same(alerts.appId(), applicationId) && same(alerts.password(), password);
    }

    /** SMS callbacks carry no password: reject only when an applicationId is present and wrong. */
    public boolean smsAllowed(String applicationId) {
        return applicationId == null || same(props.appId(), applicationId)
                || (alerts.enabled() && same(alerts.appId(), applicationId));
    }

    private static boolean same(String expected, String given) {
        if (expected == null) return false;
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), given.getBytes(StandardCharsets.UTF_8));
    }
}
