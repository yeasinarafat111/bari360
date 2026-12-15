package com.southpawn.bari360.applink;

/** The only way application code sends an SMS. Hides Applink behind a boolean. */
public interface SmsSender {

    /** Sends text to a phone (8801XXXXXXXXX). Returns true when the message was accepted. */
    boolean send(String phone, String text);

    /** For notifications: a failed SMS is logged (never the phone number or text) and never breaks the user action. */
    static boolean quietly(SmsSender sender, String phone, String text) {
        try {
            if (phone != null && sender.send(phone, text)) return true;
            org.slf4j.LoggerFactory.getLogger(SmsSender.class).warn("notification SMS was not sent");
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(SmsSender.class).warn("notification SMS failed: {}", e.getClass().getSimpleName());
        }
        return false;
    }
}
