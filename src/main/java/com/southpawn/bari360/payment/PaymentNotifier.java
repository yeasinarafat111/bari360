package com.southpawn.bari360.payment;

import com.southpawn.bari360.applink.MessageTemplates;
import com.southpawn.bari360.notify.Notifier;
import java.math.BigDecimal;
import org.springframework.stereotype.Component;

/** Every SMS about money, disputes and payouts. A failed SMS is logged and never breaks the action. */
@Component
public class PaymentNotifier {

    private final Notifier notifier;

    public PaymentNotifier(Notifier notifier) {
        this.notifier = notifier;
    }

    public void paymentConfirmed(JobParties p, BigDecimal amount) {
        String a = Money.format(amount);
        send(p.customerPhone(), MessageTemplates.paymentConfirmedCustomer(a));
        send(p.technicianPhone(), MessageTemplates.paymentConfirmedTechnician(a, p.trade()));
    }

    public void referenceRejected(JobParties p) {
        send(p.customerPhone(), MessageTemplates.paymentReferenceRejected());
    }

    public void disputeOpened(JobParties p) {
        send(p.customerPhone(), MessageTemplates.disputeOpenedCustomer());
        send(p.technicianPhone(), MessageTemplates.disputeOpenedTechnician(p.trade()));
    }

    public void inspectorAssigned(JobParties p, String inspectorPhone) {
        send(inspectorPhone, MessageTemplates.inspectorAssignedInspector(p.trade()));
        send(p.customerPhone(), MessageTemplates.inspectorAssignedParty());
        send(p.technicianPhone(), MessageTemplates.inspectorAssignedParty());
    }

    public void verdictRight(JobParties p, BigDecimal amount) {
        send(p.customerPhone(), MessageTemplates.verdictRightCustomer());
        send(p.technicianPhone(), MessageTemplates.verdictRightTechnician(Money.format(amount)));
    }

    public void verdictRefund(JobParties p, BigDecimal amount) {
        send(p.customerPhone(), MessageTemplates.verdictRefundCustomer(Money.format(amount)));
        send(p.technicianPhone(), MessageTemplates.verdictWrongTechnician());
    }

    public void verdictRedo(JobParties original, JobParties redo) {
        send(original.customerPhone(), MessageTemplates.verdictRedoCustomer(redo.technicianName() == null ? "Another technician" : redo.technicianName()));
        send(original.technicianPhone(), MessageTemplates.verdictWrongTechnician());
        send(redo.technicianPhone(), MessageTemplates.redoJobTechnician(redo.trade()));
    }

    public void payoutSent(JobParties p, BigDecimal net) {
        send(p.technicianPhone(), MessageTemplates.payoutSent(Money.format(net)));
    }

    public void refundSent(JobParties p, BigDecimal amount) {
        send(p.customerPhone(), MessageTemplates.refundSent(Money.format(amount)));
    }

    private void send(String phone, String text) {
        notifier.notify(phone, text);
    }
}
