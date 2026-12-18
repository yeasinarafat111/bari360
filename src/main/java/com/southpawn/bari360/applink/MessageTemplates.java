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

    public static String planStopped() {
        return "Your Bari360 landlord plan is stopped. You will not be charged again. Start it again any time in the app.";
    }

    public static String planStoppedAndOptedOut() {
        return "Your Bari360 landlord plan is stopped and you will not be charged again. Texts are off; send bari360 start to turn them back on.";
    }

    public static String planStopFailed() {
        return "We could not stop your Bari360 plan right now. Texts are off. Please send bari360 unsub again in a few minutes.";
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

    // ---- keyword commands (short code 21213, keyword bari360) ----

    public static String signUpPrompt(String appUrl) {
        return "Sign up at " + appUrl + " to use Bari360.";
    }

    public static String helpText() {
        return "Bari360 commands: bari360 code (landlords: your Bari Code), bari360 rent (tenants: this month's rent), "
                + "bari360 stop / bari360 start (SMS off / on), bari360 unsub (landlords: end your plan), bari360 help.";
    }

    public static String optedOut() {
        return "Bari360 will stop texting you. Sign-in codes still work. Send bari360 start to turn texts back on.";
    }

    public static String optedIn() {
        return "Bari360 texts are back on. Send bari360 stop to turn them off.";
    }

    public static String landlordsOnly() {
        return "This command is for landlords. Send bari360 help to see what you can do.";
    }

    public static String tenantsOnly() {
        return "This command is for tenants. Send bari360 help to see what you can do.";
    }

    public static String noBuildingYet() {
        return "You have no building yet. Open Bari360 to add one.";
    }

    /** Building name -> Bari Code, in the order given. */
    public static String bariCodes(java.util.Map<String, String> codeByBuilding) {
        if (codeByBuilding.size() == 1) {
            var e = codeByBuilding.entrySet().iterator().next();
            return "Your Bari Code: " + e.getValue() + " (" + e.getKey() + ")";
        }
        var parts = new java.util.ArrayList<String>();
        codeByBuilding.forEach((name, code) -> parts.add(name + " " + code));
        return "Your Bari Codes: " + String.join("; ", parts);
    }

    public static String noHomeYet() {
        return "You have no approved flat yet. Find your building in Bari360 to request one.";
    }

    /** paidOn is null while the rent is still due. */
    public static String rentStatus(String month, BigDecimal rent, String paidOn) {
        return paidOn == null
                ? "Rent for " + month + ": BDT " + money(rent) + " is due."
                : "Rent for " + month + ": BDT " + money(rent) + " was paid on " + paidOn + ". Thank you.";
    }
}
