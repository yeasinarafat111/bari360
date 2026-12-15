package com.southpawn.bari360.applink;

import org.springframework.stereotype.Component;

/** SmsSender backed by Applink /sms/send. */
@Component
public class ApplinkSmsSender implements SmsSender {

    private final ApplinkClient applink;

    public ApplinkSmsSender(ApplinkClient applink) {
        this.applink = applink;
    }

    @Override
    public boolean send(String phone, String text) {
        return ApplinkCodes.OK.equals(applink.sendSms(phone, text));
    }
}
