package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.RememberMeFilter;
import com.southpawn.bari360.auth.RememberMeService;
import com.southpawn.bari360.auth.SessionUser;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;

@Controller
public class LogoutController {
    private final RememberMeService remember;

    public LogoutController(RememberMeService remember) {
        this.remember = remember;
    }

    @PostMapping("/logout")
    public String logout(@org.springframework.web.bind.annotation.RequestParam(required = false) String to,
                         HttpSession session, HttpServletRequest request, HttpServletResponse response) {
        if (session.getAttribute(SessionUser.KEY) instanceof SessionUser u) remember.revokeAll(u.id());
        response.addHeader("Set-Cookie", RememberMeFilter.header(null, request.isSecure()));
        session.invalidate();
        return "redirect:" + com.southpawn.bari360.auth.SafeRedirect.pathOr(to, "/");
    }
}
