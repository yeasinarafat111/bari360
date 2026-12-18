package com.southpawn.bari360.notify;

import com.southpawn.bari360.applink.ApplinkSmsSender;
import com.southpawn.bari360.applink.ApplinkClient;
import com.southpawn.bari360.applink.SmsOptOutRegistry;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.stereotype.Component;

/** SMS through the optional free-alerts Applink app. Exists only when APPLINK_ALERTS_APP_ID is set. */
@Component
@ConditionalOnExpression("!'${bari360.alerts.app-id:}'.isEmpty()")
public class AlertsSmsSender extends ApplinkSmsSender {
    public AlertsSmsSender(@Qualifier("alertsApplinkClient") ApplinkClient client, SmsOptOutRegistry optOuts) {
        super(client, optOuts);
    }
}
