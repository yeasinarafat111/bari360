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

    public static String jobLandlordApprovalNeeded(String tenantName, String trade, Long jobId) {
        return tenantName + " requested a " + trade + " repair (job #" + jobId
                + "). Open Bari360 to approve who pays.";
    }

    public static String jobLandlordApproved(String trade, Long jobId, String payerLabel) {
        return "Landlord approved your " + trade + " repair (job #" + jobId + ", " + payerLabel
                + "). Sent to technician.";
    }

    public static String jobQuoted(String technicianName, String trade, Long jobId, BigDecimal price) {
        return technicianName + " quoted BDT " + money(price) + " for your " + trade + " job #" + jobId
                + ". Open Bari360 to accept.";
    }

    public static String jobStartCode(Long jobId, String startCode) {
        return "Your start code for job #" + jobId + " is " + startCode
                + ". Give this to the technician only when they arrive to begin.";
    }

    public static String jobFinishCode(Long jobId, String finishCode) {
        return "Your finish code for job #" + jobId + " is " + finishCode
                + ". Give this to the technician only after checking the finished work.";
    }

    public static String jobRatePrompt(Long jobId, String technicianName) {
        return "Job #" + jobId + " with " + technicianName
                + " is closed. Reply 'bari360 rate " + jobId + " 5' (1-5) to rate the work.";
    }

    public static String extraWorkRequested(Long jobId, String reason, BigDecimal price, boolean acGasRefill) {
        String tip = acGasRefill ? " Ask to see the gauge reading before agreeing to a refill." : "";
        return "Extra work requested on job #" + jobId + ": " + reason + " (BDT " + money(price)
                + "). Open Bari360 to approve or reject." + tip;
    }

    public static String extraWorkDecided(Long jobId, boolean approved, BigDecimal price) {
        return "Extra work on job #" + jobId + " (BDT " + money(price) + ") was "
                + (approved ? "approved" : "rejected") + ".";
    }

    public static String referenceConfirmRequest(String applicantName, String code) {
        return applicantName + " listed you as a technician reference on Bari360. Reply 'bari360 ref "
                + code + " yes' to confirm.";
    }

    public static String referenceConfirmed(String code) {
        return "Thank you. Reference " + code + " has been confirmed on Bari360.";
    }

    public static String referenceInvalid() {
        return "Reference code not found or does not match your phone. Reply 'bari360 ref <code> yes'.";
    }

    public static String ratingSaved(Long jobId, int stars) {
        return "Thank you. Your " + stars + "/5 rating for job #" + jobId + " has been saved.";
    }

    public static String ratingInvalid() {
        return "Could not save rating. Reply 'bari360 rate <jobId> <1-5>' for a closed job you requested.";
    }

    public static String rentReminder(BigDecimal rent, String month) {
        return "Rent reminder: BDT " + money(rent) + " for " + month + " is due. - Bari360";
    }

    public static String rentReceipt(BigDecimal rent, String month) {
        return "Rent received: BDT " + money(rent) + " for " + month + ". Thank you. - Bari360";
    }

    // ---- service payments, disputes and payouts ----

    public static String paymentConfirmedCustomer(String amount) {
        return "Bari360 received your payment of " + amount + ". It is held safely and paid to the technician 3 days after you close the job.";
    }

    public static String paymentConfirmedTechnician(String amount, String trade) {
        return "Payment of " + amount + " for your " + trade + " job is confirmed and held by Bari360. You can start the work.";
    }

    public static String paymentReferenceRejected() {
        return "We could not match your Bari360 payment reference. Open the job and send the correct bank or bKash reference.";
    }

    public static String disputeOpenedCustomer() {
        return "Your Bari360 dispute is open. The payment stays on hold. We will assign an inspector and text you.";
    }

    public static String disputeOpenedTechnician(String trade) {
        return "The customer opened a dispute on your " + trade + " job. The payment is on hold until an inspector decides.";
    }

    public static String inspectorAssignedInspector(String trade) {
        return "You are assigned a Bari360 " + trade + " dispute to inspect. Open the app for the checklist.";
    }

    public static String inspectorAssignedParty() {
        return "A Bari360 inspector was assigned to your disputed job and will visit you. We will text you the result.";
    }

    public static String verdictRightCustomer() {
        return "The Bari360 inspector found the work was done correctly. The payment goes to the technician.";
    }

    public static String verdictRightTechnician(String amount) {
        return "The Bari360 inspector found your work was correct. Your payout of " + amount + " is being prepared.";
    }

    public static String verdictRefundCustomer(String amount) {
        return "The Bari360 inspector found the work was not right. We will refund " + amount + " and text you when it is sent.";
    }

    public static String verdictRedoCustomer(String technicianName) {
        return "The Bari360 inspector found the work was not right. " + technicianName + " will redo it for free. Open the app for details.";
    }

    public static String verdictWrongTechnician() {
        return "The Bari360 inspector found problems with your job. You got a strike and a training task. Open the app for details.";
    }

    public static String redoJobTechnician(String trade) {
        return "You were chosen for a free " + trade + " redo job on Bari360. Open the app to see it.";
    }

    public static String payoutSent(String amount) {
        return "Bari360 sent your payout of " + amount + ". Check your bank or bKash.";
    }

    public static String refundSent(String amount) {
        return "Bari360 sent your refund of " + amount + ". Check your bank or bKash.";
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
