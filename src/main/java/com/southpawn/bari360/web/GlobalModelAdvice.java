package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.SessionUser;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalModelAdvice {
    private final CurrentUser currentUser;

    public GlobalModelAdvice(CurrentUser currentUser) {
        this.currentUser = currentUser;
    }

    @ModelAttribute("me")
    public SessionUser me(HttpSession session) {
        return currentUser.get(session).orElse(null);
    }
}
