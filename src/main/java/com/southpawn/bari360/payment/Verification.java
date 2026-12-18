package com.southpawn.bari360.payment;

/** The gateway's answer to "did this money arrive?". */
public record Verification(boolean confirmed, String note) {}
