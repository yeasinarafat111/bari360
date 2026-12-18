package com.southpawn.bari360.technician;

public interface JobEventListener {
    void onBooked(JobEvent e);

    void onStatusChanged(JobEvent e);

    default void onLandlordApprovalNeeded(JobEvent e) {}

    default void onLandlordApproved(JobEvent e) {}

    default void onQuoted(JobEvent e) {}

    default void onAccepted(JobEvent e) {}

    default void onStarted(JobEvent e) {}

    default void onClosed(JobEvent e) {}

    default void onExtraWorkRequested(JobEvent e) {}

    default void onExtraWorkDecided(JobEvent e) {}
}
