package com.southpawn.bari360.applink;

/** The only way application code sends an SMS. Hides Applink behind a boolean. */
public interface SmsSender {

    /** Sends text to a phone (8801XXXXXXXXX) unless the kind allows it to be silenced and the number opted out. */
    boolean send(String phone, String text, SmsKind kind);

    /** A notification: dropped (false) when the number has opted out. Use the 3-argument form for sign-in codes and replies. */
    default boolean send(String phone, String text) {
        return send(phone, text, SmsKind.NOTIFICATION);
    }

    /** For notifications: a failed SMS is logged (never the phone number or text) and never breaks the user action. */
    static boolean quietly(SmsSender sender, String phone, String text) {
        return quietly(phone, () -> sender.send(phone, text));
    }

    /** Same, for a sign-in code or a reply (see SmsKind). */
    static boolean quietly(SmsSender sender, String phone, String text, SmsKind kind) {
        return quietly(phone, () -> sender.send(phone, text, kind));
    }

    private static boolean quietly(String phone, java.util.function.BooleanSupplier send) {
        try {
            if (phone != null && send.getAsBoolean()) return true;
            org.slf4j.LoggerFactory.getLogger(SmsSender.class).warn("notification SMS was not sent");
        } catch (RuntimeException e) {
            org.slf4j.LoggerFactory.getLogger(SmsSender.class).warn("notification SMS failed: {}", e.getClass().getSimpleName());
        }
        return false;
    }
}
