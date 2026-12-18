package com.southpawn.bari360.payment;

import java.math.BigDecimal;
import java.util.List;

/** Read models for the payment and admin pages. */
public final class PaymentViews {
    private PaymentViews() {}

    /** A payment waiting for an admin to check the money arrived. */
    public record ConfirmRow(Long paymentId, Long jobId, String kind, String amount, String customer, String trade,
                             String method, String reference, boolean referenceSent, String sentAt, String code) {}

    /** A payment ready to be paid out. account is the technician's full payout number (admin only). */
    public record PayoutRow(Long paymentId, Long jobId, String technician, String trade, String method, String account,
                            boolean hasDetails, String amount, String percent, String commission, String net) {}

    /** A refund that still has to be sent back to the customer. */
    public record RefundRow(Long paymentId, Long jobId, String customer, String phone, String amount, String method,
                            String reference) {}

    public record TimelineStep(String title, String detail, Status status) {
        public enum Status { DONE, CURRENT, UPCOMING, PROBLEM }
    }

    /** One payment on a job page, with its timeline and what the viewer may do. */
    public record PaymentCard(Long id, String title, String amount, String state, List<TimelineStep> steps,
                              boolean canPay, boolean referenceSent, String paymentCode,
                              List<PaymentInstructions.Channel> channels, boolean bankOrBkashConfigured,
                              boolean canDispute, String disputeUntil) {}

    public record ExtraRow(Long id, String description, String amount, String status, boolean canDecide) {}

    public record DisputeRow(Long id, Long jobId, Long paymentId, String status, String customer, String technician,
                             String trade, String amount, String reason, String inspector, Long inspectorId,
                             String openedAt, int photos, int technicianStrikes) {}

    public record InspectorOption(Long id, String name, String phone) {}

    public record CheckRow(String key, String label, boolean readingRequired, Boolean passed, String reading) {}

    public record InspectionView(Long disputeId, Long jobId, String trade, String reason, String customer,
                                 String technician, String customerPhone, List<CheckRow> checks, List<Long> customerPhotos,
                                 List<Long> inspectorPhotos, String status, String verdict, String verdictNote) {}

    public static String money(BigDecimal b) {
        return Money.format(b);
    }
}
