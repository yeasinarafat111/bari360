package com.southpawn.bari360.payment;

import com.southpawn.bari360.auth.SessionUser;

/** Who is doing something, for the audit trail. userId is null for the system. */
public record Actor(Long userId, String label) {

    public static Actor system() {
        return new Actor(null, "SYSTEM");
    }

    public static Actor of(SessionUser user) {
        return new Actor(user.id(), user.role().name());
    }
}
