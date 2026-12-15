package com.southpawn.bari360.web;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.southpawn.bari360.applink.PlanAccessService;
import com.southpawn.bari360.applink.PlanAccessService.Access;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class LandlordPlanGuardTest {

    static final SessionUser LANDLORD = new SessionUser(1L, "8801712345678", Role.LANDLORD);
    static final SessionUser TENANT = new SessionUser(2L, "8801712345679", Role.TENANT);

    PlanAccessService access = mock(PlanAccessService.class);
    CurrentUser currentUser = new CurrentUser(new MockEnvironment()); // not dev: no fake landlord
    MockHttpServletRequest request = new MockHttpServletRequest("GET", "/building");
    MockHttpServletResponse response = new MockHttpServletResponse();

    LandlordPlanGuard guard(boolean enabled) {
        return new LandlordPlanGuard(access, currentUser, enabled);
    }

    void signedInAs(SessionUser u) {
        request.getSession().setAttribute(SessionUser.KEY, u);
    }

    @Test
    void activePlanPassesThrough() throws Exception {
        signedInAs(LANDLORD);
        when(access.accessFor(1L, "8801712345678")).thenReturn(Access.ALLOWED);
        assertTrue(guard(true).preHandle(request, response, new Object()));
        assertNull(response.getRedirectedUrl());
    }

    @Test
    void noPlanRedirectsToPlanPage() throws Exception {
        signedInAs(LANDLORD);
        when(access.accessFor(1L, "8801712345678")).thenReturn(Access.NEEDS_PLAN);
        assertFalse(guard(true).preHandle(request, response, new Object()));
        assertEquals("/plan", response.getRedirectedUrl());
    }

    @Test
    void lowBalanceRedirectsToTopUpPage() throws Exception {
        signedInAs(LANDLORD);
        when(access.accessFor(1L, "8801712345678")).thenReturn(Access.BLOCKED);
        assertFalse(guard(true).preHandle(request, response, new Object()));
        assertEquals("/plan/blocked", response.getRedirectedUrl());
    }

    @Test
    void tenantsAndAnonymousVisitorsAreNotChecked() throws Exception {
        assertTrue(guard(true).preHandle(request, response, new Object()));
        signedInAs(TENANT);
        assertTrue(guard(true).preHandle(request, response, new Object()));
        verifyNoInteractions(access);
    }

    @Test
    void switchedOffNeverAsksApplink() throws Exception {
        signedInAs(LANDLORD);
        assertTrue(guard(false).preHandle(request, response, new Object()));
        verifyNoInteractions(access);
    }
}
