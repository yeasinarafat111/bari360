package com.southpawn.bari360.applink;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Every SMS text the app sends lives here, so wording is changed in one place. */
public final class MessageTemplates {
    /** Applink may append an ad to each SMS, so every text stays plain ASCII and at most this long. */
    public static final int MAX_LENGTH = 100;

    private MessageTemplates() {}

    // ---- landlord plan ----
    public static String planActive() {
        return "Your Bari360 landlord plan is active.";
    }

    public static String planStopped() {
        return "Your Bari360 plan is stopped. You will not be charged again.";
    }

    public static String planStoppedAndOptedOut() {
        return "Bari360 plan stopped, no more charges. Texts are off. Send bari360 start to turn on.";
    }

    public static String planStopFailed() {
        return "We could not stop your Bari360 plan. Texts are off. Send bari360 unsub again soon.";
    }

    public static String alertsActive() {
        return "Free Bari360 SMS alerts are on. Send bari360 stop any time to turn them off.";
    }

    // ---- tenancy ----
    public static String tenancyRequested(String flat, String building) {
        return "New tenant request for flat " + t(flat, 8) + " at " + t(building, 25) + ". Open Bari360.";
    }

    public static String tenancyApproved(String flat, String building, BigDecimal rent) {
        return "Approved: flat " + t(flat, 8) + " at " + t(building, 25) + ". Rent BDT " + money(rent) + "/month.";
    }

    public static String tenancyRejected(String flat) {
        return "Your request for flat " + t(flat, 8) + " was not approved.";
    }

    // ---- technician jobs ----
    public static String jobBookedTechnician(String trade) {
        return "New " + t(trade, 12) + " job request on Bari360. Open the app to accept it.";
    }

    public static String jobBookedRequester(String technicianName, String trade) {
        return "Your " + t(trade, 12) + " request went to " + t(technicianName, 25) + ". We will text updates.";
    }

    public static String jobStatus(String technicianName, String trade, String status) {
        return "Your " + t(trade, 12) + " job with " + t(technicianName, 25) + " is now " + t(status, 12).toLowerCase() + ".";
    }

    public static String jobLandlordApprovalNeeded(String tenantName, String trade, Long jobId) {
        return t(tenantName, 20) + " wants a " + t(trade, 12) + " repair (job #" + jobId + "). Open Bari360.";
    }

    public static String jobLandlordApproved(String trade, Long jobId, String payerLabel) {
        return "Landlord approved your " + t(trade, 12) + " job #" + jobId + " (" + t(payerLabel, 14) + ").";
    }

    public static String jobQuoted(String technicianName, String trade, Long jobId, BigDecimal price) {
        return t(technicianName, 20) + " quoted BDT " + money(price) + " for " + t(trade, 12) + " job #" + jobId
                + ". Open Bari360.";
    }

    public static String jobStartCode(Long jobId, String startCode) {
        return "Start code for job #" + jobId + ": " + t(startCode, 8) + ". Give it to the technician on arrival.";
    }

    public static String jobFinishCode(Long jobId, String finishCode) {
        return "Finish code for job #" + jobId + ": " + t(finishCode, 8) + ". Share it only after checking the work.";
    }

    public static String jobRatePrompt(Long jobId, String technicianName) {
        return "Job #" + jobId + " with " + t(technicianName, 20) + " closed. Send: bari360 rate " + jobId + " 5";
    }

    public static String extraWorkRequested(Long jobId, String reason, BigDecimal price, boolean acGasRefill) {
        String tip = acGasRefill ? " Ask for gauge reading." : "";
        return "Extra work, job #" + jobId + ": " + t(reason, 14) + " BDT " + money(price) + ". Open Bari360." + tip;
    }

    public static String extraWorkDecided(Long jobId, boolean approved, BigDecimal price) {
        return "Extra work on job #" + jobId + " (BDT " + money(price) + ") was " + (approved ? "approved" : "rejected") + ".";
    }

    // ---- technician references and ratings ----
    public static String referenceConfirmRequest(String applicantName, String code) {
        return t(applicantName, 20) + " listed you as a reference. Send: bari360 ref " + t(code, 10) + " yes";
    }

    public static String referenceConfirmed(String code) {
        return "Thank you. Reference " + t(code, 10) + " is confirmed on Bari360.";
    }

    public static String referenceInvalid() {
        return "Reference code not found. Send: bari360 ref <code> yes";
    }

    public static String ratingSaved(Long jobId, int stars) {
        return "Thank you. Your " + stars + "/5 rating for job #" + jobId + " is saved.";
    }

    public static String ratingInvalid() {
        return "Could not save rating. Send: bari360 rate <jobId> <1-5> for your closed job.";
    }

    // ---- rent ----
    public static String rentReminder(BigDecimal rent, String month) {
        return "Rent reminder: BDT " + money(rent) + " for " + t(month, 10) + " is due. - Bari360";
    }

    public static String rentReceipt(BigDecimal rent, String month) {
        return "Rent received: BDT " + money(rent) + " for " + t(month, 10) + ". Thank you. - Bari360";
    }

    // ---- service payments, disputes and payouts ----
    public static String paymentConfirmedCustomer(String amount) {
        return "Bari360 got your payment of " + t(amount, 16) + ". It is held until 3 days after the job closes.";
    }

    public static String paymentConfirmedTechnician(String amount, String trade) {
        return "Payment of " + t(amount, 16) + " for your " + t(trade, 12) + " job is held by Bari360. Start work.";
    }

    public static String paymentReferenceRejected() {
        return "We could not match your payment reference. Open the job and send the right one.";
    }

    public static String disputeOpenedCustomer() {
        return "Your Bari360 dispute is open. Payment stays on hold. An inspector will be assigned.";
    }

    public static String disputeOpenedTechnician(String trade) {
        return "A customer opened a dispute on your " + t(trade, 12) + " job. Payment is on hold.";
    }

    public static String inspectorAssignedInspector(String trade) {
        return "New " + t(trade, 12) + " dispute assigned to you on Bari360. Open the app for the checklist.";
    }

    public static String inspectorAssignedParty() {
        return "An inspector was assigned to your disputed job. We will text you the result.";
    }

    public static String verdictRightCustomer() {
        return "The inspector found the work was done correctly. Payment goes to the technician.";
    }

    public static String verdictRightTechnician(String amount) {
        return "The inspector found your work correct. Payout of " + t(amount, 16) + " is being prepared.";
    }

    public static String verdictRefundCustomer(String amount) {
        return "The inspector found the work not right. We will refund " + t(amount, 16) + " and text you.";
    }

    public static String verdictRedoCustomer(String technicianName) {
        return "The inspector found the work not right. " + t(technicianName, 25) + " will redo it free.";
    }

    public static String verdictWrongTechnician() {
        return "The inspector found problems with your job. You got a strike and a training task.";
    }

    public static String redoJobTechnician(String trade) {
        return "You were chosen for a free " + t(trade, 12) + " redo job on Bari360. Open the app.";
    }

    public static String payoutSent(String amount) {
        return "Bari360 sent your payout of " + t(amount, 16) + ". Check your bank or bKash.";
    }

    public static String refundSent(String amount) {
        return "Bari360 sent your refund of " + t(amount, 16) + ". Check your bank or bKash.";
    }

    /** 12000.00 -> "12,000"; no decimals, rent is whole taka. */
    private static String money(BigDecimal amount) {
        return amount == null ? "0" : String.format("%,d", amount.setScale(0, RoundingMode.HALF_UP).longValue());
    }

    /** A variable part of a text: ASCII only (Bangla names are dropped), trimmed, cut to max characters. */
    static String t(String value, int max) {
        if (value == null) return "-";
        String ascii = value.replaceAll("[^\\x20-\\x7E]", "").replaceAll("\\s+", " ").trim();
        if (ascii.isEmpty()) return "-";
        return ascii.length() <= max ? ascii : ascii.substring(0, max).trim();
    }

    // ---- keyword commands (short code 21213, keyword bari360) ----
    public static String signUpPrompt(String appUrl) {
        return "Sign up at " + t(appUrl, 50) + " to use Bari360.";
    }

    public static String helpText() {
        return "bari360 code, bari360 rent, bari360 stop/start, bari360 unsub, bari360 help";
    }

    public static String optedOut() {
        return "Bari360 will stop texting you. Send bari360 start to turn texts back on.";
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

    /** Building name -> Bari Code, in the order given. Long lists are cut to the first buildings that fit. */
    public static String bariCodes(java.util.Map<String, String> codeByBuilding) {
        if (codeByBuilding.size() == 1) {
            var e = codeByBuilding.entrySet().iterator().next();
            return "Your Bari Code: " + t(e.getValue(), 8) + " (" + t(e.getKey(), 30) + ")";
        }
        var out = new StringBuilder("Bari Codes: ");
        boolean first = true;
        for (var e : codeByBuilding.entrySet()) {
            String part = (first ? "" : "; ") + t(e.getKey(), 14) + " " + t(e.getValue(), 8);
            if (out.length() + part.length() > MAX_LENGTH - 5) {
                out.append("...");
                break;
            }
            out.append(part);
            first = false;
        }
        return out.toString();
    }

    public static String noHomeYet() {
        return "You have no approved flat yet. Find your building in Bari360 to request one.";
    }

    /** paidOn is null while the rent is still due. */
    public static String rentStatus(String month, BigDecimal rent, String paidOn) {
        return paidOn == null
                ? "Rent for " + t(month, 10) + ": BDT " + money(rent) + " is due."
                : "Rent for " + t(month, 10) + ": BDT " + money(rent) + " was paid on " + t(paidOn, 12) + ". Thank you.";
    }
}
