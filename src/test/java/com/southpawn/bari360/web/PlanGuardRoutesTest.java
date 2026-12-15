package com.southpawn.bari360.web;

import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.applink.PlanAccessService;
import com.southpawn.bari360.applink.PlanAccessService.Access;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/** The guard wired into the real routes, with the plan check switched on. */
@SpringBootTest(properties = "bari360.plan-check=true")
@AutoConfigureMockMvc
class PlanGuardRoutesTest {

    static final SessionUser LANDLORD = new SessionUser(1L, "8801700000000", Role.LANDLORD);
    static final SessionUser TENANT = new SessionUser(2L, "8801700000009", Role.TENANT);
    static final String[] LANDLORD_ROUTES = {"/building", "/building/new", "/building/1", "/tenancy/requests", "/jobs"};

    @Autowired MockMvc mvc;
    @MockitoBean PlanAccessService access;

    @Test
    void landlordWithoutAPlanIsSentToPlanOnEveryLandlordRoute() throws Exception {
        when(access.accessFor(anyLong(), anyString())).thenReturn(Access.NEEDS_PLAN);
        for (String path : LANDLORD_ROUTES) {
            mvc.perform(get(path).sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(redirectedUrl("/plan"));
        }
        mvc.perform(post("/building").param("name", "X").param("lat", "23.8").param("lng", "90.4")
                .sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(redirectedUrl("/plan"));
    }

    @Test
    void blockedLandlordSeesTheTopUpPage() throws Exception {
        when(access.accessFor(anyLong(), anyString())).thenReturn(Access.BLOCKED);
        mvc.perform(get("/building").sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(redirectedUrl("/plan/blocked"));
        mvc.perform(get("/plan/blocked").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk());
    }

    @Test
    void landlordWithAPlanReachesTheirPages() throws Exception {
        when(access.accessFor(anyLong(), anyString())).thenReturn(Access.ALLOWED);
        mvc.perform(get("/building/new").sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(status().isOk());
        mvc.perform(get("/tenancy/requests").sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(status().isOk());
        mvc.perform(get("/jobs").sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(status().isOk());
    }

    @Test
    void planPagePublicPagesAndTenantsAreNeverGuarded() throws Exception {
        when(access.accessFor(anyLong(), anyString())).thenReturn(Access.NEEDS_PLAN);
        mvc.perform(get("/plan").sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(status().isOk());
        mvc.perform(get("/").sessionAttr(SessionUser.KEY, LANDLORD)).andExpect(status().isOk());
        mvc.perform(get("/find")).andExpect(status().isOk());
        mvc.perform(get("/jobs").sessionAttr(SessionUser.KEY, TENANT)).andExpect(status().isOk());
        mvc.perform(get("/me").sessionAttr(SessionUser.KEY, TENANT)).andExpect(status().isOk());
        verify(access, never()).accessFor(eq(TENANT.id()), anyString());
    }
}
