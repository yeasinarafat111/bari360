package com.southpawn.bari360.applink;

/** What the landlord sees about their plan: ready-made label and badge variant, so templates hold no logic. */
public record PlanView(String status, String label, String variant, boolean active, boolean otpPending) {

    /** Show the "Stop plan" button: the plan is running or paused for low balance. */
    public boolean canStop() {
        return active || blocked();
    }

    public boolean blocked() {
        return "TEMPORARY_BLOCKED".equals(status);
    }
}
