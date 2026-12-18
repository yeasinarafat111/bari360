package com.southpawn.bari360.payment;

/**
 * How money gets from a customer to Bari360. Only ManualPaymentGateway exists for now (bank transfer or bKash,
 * checked by an admin). An online gateway can be added later as a second implementation without touching
 * PaymentService.
 */
public interface PaymentGateway {

    /** Tells the customer how to pay this payment. */
    PaymentInstructions initiate(Payment payment);

    /** Checks whether the payment really arrived. {@code reviewer} is who is asking (an admin for manual checks). */
    Verification verify(Payment payment, Actor reviewer);
}
