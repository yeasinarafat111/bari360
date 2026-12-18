package com.southpawn.bari360.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.applink.PlanView;
import com.southpawn.bari360.applink.SubscriptionService;
import com.southpawn.bari360.applink.SubscriptionService.StartResult;
import com.southpawn.bari360.applink.SubscriptionService.VerifyResult;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class PlanControllerTest {

    static final SessionUser LANDLORD = new SessionUser(1L, "8801700000000", Role.LANDLORD);
    static final SessionUser TENANT = new SessionUser(2L, "8801700000009", Role.TENANT);

    @Autowired MockMvc mvc;
    @MockitoBean SubscriptionService plans;

    @BeforeEach
    void defaultView() {
        when(plans.view(anyLong())).thenReturn(new PlanView(null, "No plan yet", "pending", false, false));
    }

    @Test
    void planPageShowsTheStartButtonWithThePrice() throws Exception {
        mvc.perform(get("/plan").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Start plan (BDT 3/day)")));
    }

    @Test
    void planPageShowsTheOtpFormWhileACodeIsPending() throws Exception {
        when(plans.view(1L)).thenReturn(new PlanView(null, "Waiting for your code", "pending", false, true));
        mvc.perform(get("/plan").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Verify code")));
    }

    @Test
    void nonLandlordsAreSentToLogin() throws Exception {
        mvc.perform(get("/plan").sessionAttr(SessionUser.KEY, TENANT)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/plan/start").sessionAttr(SessionUser.KEY, TENANT)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/plan/verify").param("otp", "123456").sessionAttr(SessionUser.KEY, TENANT))
                .andExpect(redirectedUrl("/login"));
        verify(plans, never()).startPlan(anyLong(), anyString(), anyBoolean());
    }

    @Test
    void startRedirectsBackWithAToast() throws Exception {
        when(plans.startPlan(1L, "8801700000000", true)).thenReturn(StartResult.OTP_SENT);
        mvc.perform(post("/plan/start").param("consent", "true").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(redirectedUrl("/plan")).andExpect(flash().attribute("toastOk", "We sent a code to your phone."));
    }

    @Test
    void startWithoutTheTickIsRefusedWithAClearMessage() throws Exception {
        when(plans.startPlan(1L, "8801700000000", false)).thenReturn(StartResult.CONSENT_REQUIRED);
        mvc.perform(post("/plan/start").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(redirectedUrl("/plan"))
                .andExpect(flash().attribute("toastError", "Tick the box to agree to the daily charge, then try again."));
    }

    @Test
    void planPageShowsTheConsentCheckboxWithTheExactWording() throws Exception {
        mvc.perform(get("/plan").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(content().string(containsString("name=\"consent\"")))
                .andExpect(content().string(containsString("I agree to be charged BDT 3 per day from my mobile balance")));
    }

    @Test
    void verifyOutcomesBecomeClearMessages() throws Exception {
        record Case(VerifyResult result, String attr, String text) {}
        for (var c : new Case[]{
                new Case(VerifyResult.ACTIVATED, "toastOk", "Your plan is active."),
                new Case(VerifyResult.WRONG_OTP, "toastError", "That code is wrong. Check the SMS and try again."),
                new Case(VerifyResult.EXPIRED, "toastError", "That code has expired. Start the plan again for a new code."),
                new Case(VerifyResult.TOO_MANY_ATTEMPTS, "toastError", "Too many wrong codes. Start the plan again for a new code.")}) {
            when(plans.verifyOtp(1L, "8801700000000", "123456")).thenReturn(c.result());
            mvc.perform(post("/plan/verify").param("otp", "123456").sessionAttr(SessionUser.KEY, LANDLORD))
                    .andExpect(redirectedUrl("/plan")).andExpect(flash().attribute(c.attr(), c.text()));
        }
    }

    @Test
    void badOtpInputIsRejectedBeforeTheServiceIsCalled() throws Exception {
        when(plans.view(1L)).thenReturn(new PlanView(null, "Waiting for your code", "pending", false, true));
        mvc.perform(post("/plan/verify").param("otp", "abc").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Enter the code from the SMS")));
        mvc.perform(post("/plan/verify").param("otp", " ").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Enter the code from the SMS")));
        mvc.perform(post("/plan/verify").sessionAttr(SessionUser.KEY, LANDLORD)) // no otp parameter at all
                .andExpect(status().isOk()).andExpect(content().string(containsString("Enter the code from the SMS")));
        verify(plans, never()).verifyOtp(anyLong(), anyString(), any());
    }

    @Test
    void blockedPageAsksForATopUp() throws Exception {
        mvc.perform(get("/plan/blocked").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Please top up your balance")));
    }

    @Test
    void stopPageAsksFirstAndChangesNothing() throws Exception {
        mvc.perform(get("/plan/stop").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Stop your plan?")))
                .andExpect(content().string(containsString("Yes, stop my plan")));
        verify(plans, never()).stopPlanAndConfirm(anyLong(), anyString());
    }

    @Test
    void confirmingStopsThePlanWithAToast() throws Exception {
        when(plans.stopPlanAndConfirm(1L, "8801700000000")).thenReturn(SubscriptionService.StopResult.STOPPED);
        mvc.perform(post("/plan/stop").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(redirectedUrl("/plan"))
                .andExpect(flash().attribute("toastOk", "Your plan is stopped. We sent you an SMS to confirm."));

        when(plans.stopPlanAndConfirm(1L, "8801700000000")).thenReturn(SubscriptionService.StopResult.FAILED);
        mvc.perform(post("/plan/stop").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(flash().attribute("toastError", "We could not stop your plan. Please try again in a minute."));
    }

    @Test
    void nonLandlordsCannotStopAPlan() throws Exception {
        mvc.perform(get("/plan/stop").sessionAttr(SessionUser.KEY, TENANT)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/plan/stop").sessionAttr(SessionUser.KEY, TENANT)).andExpect(redirectedUrl("/login"));
        verify(plans, never()).stopPlanAndConfirm(anyLong(), anyString());
    }

    @Test
    void anActivePlanShowsAStopButtonLeadingToTheConfirmationStep() throws Exception {
        when(plans.view(1L)).thenReturn(new PlanView("REGISTERED", "Plan active", "success", true, false));
        mvc.perform(get("/plan").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(content().string(containsString("href=\"/plan/stop\"")))
                .andExpect(content().string(containsString("Stop plan")));
    }
}
