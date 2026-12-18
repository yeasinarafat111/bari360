package com.southpawn.bari360.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/** No session but a valid remember-me cookie: sign the person in again (new session id, so no fixation). */
@Component
public class RememberMeFilter extends OncePerRequestFilter {
    public static final String COOKIE = "b360_rm";
    private final RememberMeService remember;

    public RememberMeFilter(RememberMeService remember) {
        this.remember = remember;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest req, HttpServletResponse res, FilterChain chain)
            throws ServletException, IOException {
        var cookie = cookie(req);
        if (cookie != null && !signedIn(req)) {
            remember.resolve(cookie).ifPresent(u -> {
                var session = req.getSession(true);
                session.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
            });
        }
        chain.doFilter(req, res);
    }

    private static boolean signedIn(HttpServletRequest req) {
        var s = req.getSession(false);
        return s != null && s.getAttribute(SessionUser.KEY) != null;
    }

    private static String cookie(HttpServletRequest req) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) if (COOKIE.equals(c.getName())) return c.getValue();
        return null;
    }

    /** The Set-Cookie header value for a fresh cookie (value null or empty clears it). */
    public static String header(String value, boolean secure) {
        long maxAge = value == null ? 0 : RememberMeService.TTL.toSeconds();
        return COOKIE + "=" + (value == null ? "" : value) + "; Max-Age=" + maxAge + "; Path=/; HttpOnly; SameSite=Lax"
                + (secure ? "; Secure" : "");
    }
}
