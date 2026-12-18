package com.southpawn.bari360.applink;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

/** SmsSender backed by Applink /sms/send. Notifications to a number that sent "stop" are not sent. */
@Component
@org.springframework.context.annotation.Primary
public class ApplinkSmsSender implements SmsSender {

    private static final Logger log = LoggerFactory.getLogger(ApplinkSmsSender.class);

    private final ApplinkClient applink;
    private final SmsOptOutRegistry optOuts;

    public ApplinkSmsSender(ApplinkClient applink, SmsOptOutRegistry optOuts) {
        this.applink = applink;
        this.optOuts = optOuts;
    }

    @Override
    public boolean send(String phone, String text, SmsKind kind) {
        if (kind == SmsKind.NOTIFICATION && optOuts.isOptedOut(phone)) {
            log.info("SMS skipped: recipient {} opted out", LogRedaction.msisdn(phone));
            return false;
        }
        return ApplinkCodes.OK.equals(applink.sendSms(phone, text));
    }
}
