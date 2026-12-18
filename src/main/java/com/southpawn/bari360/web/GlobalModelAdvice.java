package com.southpawn.bari360.web;

import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.notify.NotificationService;
import jakarta.servlet.http.HttpSession;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class GlobalModelAdvice {
    private final CurrentUser currentUser;
    private final NotificationService notifications;

    public GlobalModelAdvice(CurrentUser currentUser, NotificationService notifications) {
        this.currentUser = currentUser;
        this.notifications = notifications;
    }

    @ModelAttribute("me")
    public SessionUser me(HttpSession session) {
        return currentUser.get(session).orElse(null);
    }

    /** The bell's number. 0 when signed out. */
    @ModelAttribute("unreadCount")
    public long unreadCount(HttpSession session) {
        return currentUser.get(session).map(u -> notifications.unread(u.id())).orElse(0L);
    }
}
