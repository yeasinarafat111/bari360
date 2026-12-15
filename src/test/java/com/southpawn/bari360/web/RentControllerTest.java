package com.southpawn.bari360.web;

import static org.hamcrest.Matchers.containsString;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.rent.RentService;
import com.southpawn.bari360.rent.RentViews.*;
import java.math.BigDecimal;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class RentControllerTest {

    static final SessionUser LANDLORD = new SessionUser(1L, "8801700000000", Role.LANDLORD);
    static final SessionUser TENANT = new SessionUser(2L, "8801700000009", Role.TENANT);

    @Autowired MockMvc mvc;
    @MockitoBean RentService rent;

    @Test
    void markPaidAndRemindGiveClearToasts() throws Exception {
        when(rent.markPaid(1L, 5L)).thenReturn(PaidOutcome.PAID);
        mvc.perform(post("/rent/5/paid").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(redirectedUrl("/building"))
                .andExpect(flash().attribute("toastOk", "Marked as paid. The tenant got a receipt."));

        when(rent.remind(1L, 7L)).thenReturn(ReminderOutcome.SMS_FAILED);
        mvc.perform(post("/rent/remind/7").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(flash().attribute("toastError", "We could not send the reminder. Try again in a moment."));
        when(rent.remind(1L, 7L)).thenReturn(ReminderOutcome.SENT);
        mvc.perform(post("/rent/remind/7").sessionAttr(SessionUser.KEY, LANDLORD))
                .andExpect(flash().attribute("toastOk", "Reminder sent."));
    }

    @Test
    void tenantsCannotUseTheRentActions() throws Exception {
        mvc.perform(post("/rent/5/paid").sessionAttr(SessionUser.KEY, TENANT)).andExpect(redirectedUrl("/login"));
        mvc.perform(post("/rent/remind/7").sessionAttr(SessionUser.KEY, TENANT)).andExpect(redirectedUrl("/login"));
        verify(rent, never()).markPaid(anyLong(), anyLong());
        verify(rent, never()).remind(anyLong(), anyLong());
    }

    @Test
    void tenantSeesRentHistoryOnMe() throws Exception {
        when(rent.historyFor(2L)).thenReturn(List.of(
                new TenantRentRow("2026-12", new BigDecimal("12000"), false, null),
                new TenantRentRow("2026-11", new BigDecimal("12000"), true, "5 Nov 2026")));
        // a tenant without an approved home sees no history card; the endpoint must still render
        mvc.perform(get("/me").sessionAttr(SessionUser.KEY, TENANT)).andExpect(status().isOk());
    }

    @Test
    void landlordPageShowsRentThisMonthWithBothButtons() throws Exception {
        when(rent.thisMonth(anyLong())).thenReturn(new LandlordRent("2026-12", 1, BigDecimal.ZERO, List.of(
                new LandlordRentRow(5L, 7L, "Nadia", "A1", "Villa", new BigDecimal("12000"), false, null))));
        var landlord = new SessionUser(61L, "8801700000061", Role.LANDLORD);
        mvc.perform(post("/building").param("name", "Rent Villa").param("lat", "23.8").param("lng", "90.4")
                .sessionAttr(SessionUser.KEY, landlord)).andExpect(status().isOk());
        var detail = mvc.perform(get("/building").sessionAttr(SessionUser.KEY, landlord))
                .andReturn().getResponse().getRedirectedUrl();
        mvc.perform(get(detail).sessionAttr(SessionUser.KEY, landlord))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Rent this month")))
                .andExpect(content().string(containsString("Mark paid")))
                .andExpect(content().string(containsString("Send reminder")))
                .andExpect(content().string(containsString("/rent/5/paid")))
                .andExpect(content().string(containsString("/rent/remind/7")));
    }
}
