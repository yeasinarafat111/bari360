package com.southpawn.bari360.web;

import com.southpawn.bari360.applink.PlanAccessService;
import com.southpawn.bari360.auth.Role;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.HandlerInterceptor;

/**
 * Landlord-only routes need an active plan. Landlords without one go to /plan; landlords whose balance
 * is too low go to the top-up page. Anyone who is not a landlord passes through (their controller decides).
 * Switch off with bari360.plan-check=false (the dev profile does).
 */
@Component
public class LandlordPlanGuard implements HandlerInterceptor {

    private final PlanAccessService access;
    private final CurrentUser currentUser;
    private final boolean enabled;

    public LandlordPlanGuard(PlanAccessService access, CurrentUser currentUser,
                             @Value("${bari360.plan-check:true}") boolean enabled) {
        this.access = access;
        this.currentUser = currentUser;
        this.enabled = enabled;
    }

    @Override
    public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) throws Exception {
        if (!enabled) return true;
        var user = currentUser.get(request.getSession(), Role.LANDLORD);
        if (user.isEmpty()) return true;

        switch (access.accessFor(user.get().id(), user.get().phone())) {
            case ALLOWED:
                return true;
            case BLOCKED:
                response.sendRedirect("/plan/blocked");
                return false;
            default:
                response.sendRedirect("/plan");
                return false;
        }
    }
}
