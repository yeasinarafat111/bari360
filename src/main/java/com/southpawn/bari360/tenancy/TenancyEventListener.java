package com.southpawn.bari360.tenancy;

public interface TenancyEventListener {
    void onRequested(TenancyEvent e);

    void onApproved(TenancyEvent e);

    void onRejected(TenancyEvent e);
}
