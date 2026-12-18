package com.southpawn.bari360.payment;

import java.util.List;

/** What a customer must do to pay: a code to quote, and one or more ways to pay. */
public record PaymentInstructions(String paymentCode, List<Channel> channels) {

    public record Channel(com.southpawn.bari360.technician.PayoutMethod method, String title, List<Line> lines) {}

    public record Line(String label, String value) {}
}
