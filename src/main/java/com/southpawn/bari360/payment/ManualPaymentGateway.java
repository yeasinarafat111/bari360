package com.southpawn.bari360.payment;

import com.southpawn.bari360.config.PaymentProperties;
import com.southpawn.bari360.technician.PayoutMethod;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Component;

/**
 * Bank transfer or bKash to Bari360's own account. Nothing is verified automatically: the customer types the
 * transaction reference and an admin checks it against the real account before confirming.
 */
@Component
public class ManualPaymentGateway implements PaymentGateway {

    private final PaymentProperties props;

    public ManualPaymentGateway(PaymentProperties props) {
        this.props = props;
    }

    @Override
    public PaymentInstructions initiate(Payment payment) {
        List<PaymentInstructions.Channel> channels = new ArrayList<>();
        if (props.bankConfigured()) {
            List<PaymentInstructions.Line> lines = new ArrayList<>();
            add(lines, "Bank", props.bankName());
            add(lines, "Account name", props.bankAccountName());
            add(lines, "Account number", props.bankAccountNumber());
            add(lines, "Branch", props.bankBranch());
            channels.add(new PaymentInstructions.Channel(PayoutMethod.BANK, "Bank transfer", lines));
        }
        if (props.bkashConfigured()) {
            channels.add(new PaymentInstructions.Channel(PayoutMethod.BKASH, "bKash",
                    List.of(new PaymentInstructions.Line("bKash number", props.bkash()))));
        }
        return new PaymentInstructions(codeFor(payment), List.copyOf(channels));
    }

    @Override
    public Verification verify(Payment payment, Actor reviewer) {
        if (!"ADMIN".equals(reviewer.label())) {
            return new Verification(false, "Only an admin can confirm a bank or bKash payment.");
        }
        if (!payment.referenceSubmitted()) {
            return new Verification(false, "The customer has not sent a transaction reference yet.");
        }
        return new Verification(true, "Admin checked the transaction reference.");
    }

    /** Short code the customer writes in the transfer note, so staff can match it. */
    static String codeFor(Payment payment) {
        return payment.getId() == null ? "B360" : String.format("B360-%05d", payment.getId());
    }

    private static void add(List<PaymentInstructions.Line> lines, String label, String value) {
        if (value != null && !value.isBlank()) lines.add(new PaymentInstructions.Line(label, value));
    }
}
