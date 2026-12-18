package com.southpawn.bari360.technician;

/** How Bari360 pays a technician (and how a customer pays Bari360). */
public enum PayoutMethod {
    BANK("Bank transfer"), BKASH("bKash");

    private final String label;

    PayoutMethod(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
