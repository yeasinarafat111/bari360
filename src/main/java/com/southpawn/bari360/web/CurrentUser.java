package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import jakarta.servlet.http.HttpSession;
import java.util.Optional;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Component;

/** Session user; in the dev profile only, falls back to a fake landlord so pages can be tested. */
@Component
public class CurrentUser {
    private static final SessionUser DEV_LANDLORD = new SessionUser(1L, "8801700000000", Role.LANDLORD);
    private final boolean dev;

    public CurrentUser(Environment env) {
        this.dev = env.acceptsProfiles(Profiles.of("dev"));
    }

    public Optional<SessionUser> get(HttpSession session) {
        Object o = session.getAttribute(SessionUser.KEY);
        if (o instanceof SessionUser u) return Optional.of(u);
        return dev ? Optional.of(DEV_LANDLORD) : Optional.empty();
    }

    /** Current user, only if they have one of the given roles. */
    public Optional<SessionUser> get(HttpSession session, Role... roles) {
        var allowed = java.util.Set.of(roles);
        return get(session).filter(u -> allowed.contains(u.role()));
    }
}
