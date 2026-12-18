package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.SmsCallback;
import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import java.util.regex.Pattern;

/** Schema checks for inbound callbacks: required fields present, bounded length, plain characters only. */
final class CallbackPayloads {
    private CallbackPayloads() {}

    private static final Pattern ID = Pattern.compile("[A-Za-z0-9_.-]{1,64}");
    
    private static final Pattern STATUS = Pattern.compile("[A-Za-z_ ]{1,40}");
    private static final Pattern STAMP = Pattern.compile("\\d{10}|\\d{14}");

    static boolean valid(SmsCallback b) {
        return matches(ID, b.requestId()) && matches(STATUS, b.deliveryStatus())
                && (b.destinationAddress() == null || com.southpawn.bari360.auth.SubscriberIds.valid(b.destinationAddress()));
    }

    static boolean valid(SmsReceive b) {
        return com.southpawn.bari360.auth.SubscriberIds.valid(b.sourceAddress()) && b.message() != null && b.message().length() <= 1000
                && (b.requestId() == null || matches(ID, b.requestId()));
    }

    static boolean valid(SubscriptionNotification b) {
        return com.southpawn.bari360.auth.SubscriberIds.valid(b.subscriberId()) && matches(STATUS, b.status())
                && (b.timeStamp() == null || matches(STAMP, b.timeStamp()));
    }

    private static boolean matches(Pattern p, String v) {
        return v != null && p.matcher(v).matches();
    }
}
