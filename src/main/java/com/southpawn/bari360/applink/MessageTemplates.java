package com.southpawn.bari360.applink;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Every SMS text the app sends lives here, so wording is changed in one place. */
public final class MessageTemplates {
    private MessageTemplates() {}

    public static String signInCode(String code) {
        return "Bari360 sign-in code: " + code + ". Valid for 5 minutes.";
    }

    public static String planActive() {
        return "Your Bari360 landlord plan is active.";
    }

    public static String tenancyRequested(String flat, String building) {
        return "New tenant request for flat " + flat + " at " + building + ". Open Bari360 to review.";
    }

    public static String tenancyApproved(String flat, String building, BigDecimal rent) {
        return "You are approved for flat " + flat + " at " + building + ". Rent BDT " + money(rent) + "/month.";
    }

    public static String tenancyRejected(String flat) {
        return "Your request for flat " + flat + " was not approved.";
    }

    public static String jobBookedTechnician(String trade) {
        return "New " + trade + " job request on Bari360. Open the app to accept it.";
    }

    public static String jobBookedRequester(String technicianName, String trade) {
        return "Your " + trade + " request was sent to " + technicianName + ". We will text you when it changes.";
    }

    public static String jobStatus(String technicianName, String trade, String status) {
        return "Your " + trade + " job with " + technicianName + " is now " + status.toLowerCase() + ".";
    }

    public static String rentReminder(BigDecimal rent, String month) {
        return "Rent reminder: BDT " + money(rent) + " for " + month + " is due. - Bari360";
    }

    public static String rentReceipt(BigDecimal rent, String month) {
        return "Rent received: BDT " + money(rent) + " for " + month + ". Thank you. - Bari360";
    }

    /** 12000.00 -> "12,000"; no decimals, rent is whole taka. */
    private static String money(BigDecimal amount) {
        return amount == null ? "0" : String.format("%,d", amount.setScale(0, RoundingMode.HALF_UP).longValue());
    }
}
