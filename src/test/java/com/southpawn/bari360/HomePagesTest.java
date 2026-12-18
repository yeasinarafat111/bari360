package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/**
 * The home page signed out and signed in. Runs on the prod profile (like ProdProfileTest) because the dev profile
 * treats a visitor as a fake signed-in landlord.
 */
@SpringBootTest(properties = {
        "DB_URL=jdbc:h2:mem:prodtest;DB_CLOSE_DELAY=-1", "DB_USER=sa", "DB_PASSWORD=x",
        "APPLINK_APP_ID=APP_TEST", "APPLINK_PASSWORD=test-password", "APPLINK_BASE_URL=http://127.0.0.1:1",
        "APP_BASE_URL=https://bari360.example"})
@ActiveProfiles("prod")
@AutoConfigureMockMvc
@Transactional
class HomePagesTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;

    MockHttpSession signedIn(String phone, String name, Role role, boolean demo) {
        var u = new User();
        u.setPhone(phone);
        u.setName(name);
        u.setRole(role);
        u.setDemo(demo);
        u = users.save(u);
        var s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    @Test
    void signedOutKeepsTheInviteAndTheThreeRoleButtons() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk())
                .andExpect(content().string(containsString("New here?")))
                .andExpect(content().string(containsString("I'm a landlord")))
                .andExpect(content().string(containsString("I'm a tenant")))
                .andExpect(content().string(containsString("Become a technician")))
                .andExpect(content().string(containsString("Find address")))
                .andExpect(content().string(not(containsString("Welcome back"))))
                // the old SMS promises are gone
                .andExpect(content().string(containsString("send a request and get approved.")))
                .andExpect(content().string(containsString("Both of you get a notification. Rent records and reminders follow.")))
                .andExpect(content().string(not(containsString("by SMS"))))
                .andExpect(content().string(not(containsString("get an SMS"))));
    }

    @Test
    void aLandlordIsWelcomedWithTheirShortcutsAndNoSignUpButtons() throws Exception {
        var s = signedIn("8801755500001", "Rahim", Role.LANDLORD, false);
        mvc.perform(get("/").session(s)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Welcome back, Rahim")))
                .andExpect(content().string(containsString("href=\"/building\"")))
                .andExpect(content().string(containsString("href=\"/tenancy/requests\"")))
                .andExpect(content().string(containsString("Find a technician")))
                .andExpect(content().string(not(containsString("New here?"))))
                .andExpect(content().string(not(containsString("I'm a landlord"))))
                .andExpect(content().string(not(containsString("I'm a tenant"))))
                .andExpect(content().string(not(containsString("Become a technician"))))
                .andExpect(content().string(not(containsString("Demo account"))))
                .andExpect(content().string(containsString("Find address"))); // the Bari Code search stays
    }

    @Test
    void aTechnicianSeesMyJobsAndMyProfile() throws Exception {
        var s = signedIn("8801755500002", "Karim", Role.TECHNICIAN, false);
        mvc.perform(get("/").session(s)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Welcome back, Karim")))
                .andExpect(content().string(containsString("href=\"/jobs\"")))
                .andExpect(content().string(containsString("href=\"/technician/profile\"")))
                .andExpect(content().string(containsString("My profile")))
                .andExpect(content().string(not(containsString("New here?"))))
                .andExpect(content().string(not(containsString("Become a technician"))))
                .andExpect(content().string(containsString("Find address")));
    }

    @Test
    void aDemoAccountGetsTheBadgeAndAnUnnamedUserJustGetsWelcomeBack() throws Exception {
        mvc.perform(get("/").session(signedIn("8801755500003", "Demo Landlord", Role.LANDLORD, true)))
                .andExpect(content().string(containsString("Demo account")));
        mvc.perform(get("/").session(signedIn("8801755500004", null, Role.TENANT, false)))
                .andExpect(content().string(containsString("Welcome back")))
                .andExpect(content().string(containsString("href=\"/tenancy/find\"")))   // no home yet
                .andExpect(content().string(containsString("href=\"/technicians\"")));
        mvc.perform(get("/").session(signedIn("8801755500005", "Admin", Role.ADMIN, false)))
                .andExpect(content().string(containsString("href=\"/admin\"")));
        mvc.perform(get("/").session(signedIn("8801755500006", "Ins", Role.INSPECTOR, false)))
                .andExpect(content().string(containsString("href=\"/inspector\"")));
    }
}
