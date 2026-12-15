package com.southpawn.bari360.technician;

public interface JobEventListener {
    void onBooked(JobEvent e);

    void onStatusChanged(JobEvent e);
}
