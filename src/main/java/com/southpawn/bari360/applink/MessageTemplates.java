package com.southpawn.bari360.applink;

/** Every SMS text the app sends lives here, so wording is changed in one place. */
public final class MessageTemplates {
    private MessageTemplates() {}

    public static String signInCode(String code) {
        return "Bari360 sign-in code: " + code + ". Valid for 5 minutes.";
    }

    public static String planActive() {
        return "Your Bari360 landlord plan is active.";
    }
}
