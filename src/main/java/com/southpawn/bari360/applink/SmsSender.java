package com.southpawn.bari360.applink;

/** The only way application code sends an SMS. Hides Applink behind a boolean. */
public interface SmsSender {

    /** Sends text to a phone (8801XXXXXXXXX). Returns true when the message was accepted. */
    boolean send(String phone, String text);
}
