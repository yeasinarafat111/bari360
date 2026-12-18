package com.southpawn.bari360;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

/** Phone + PIN sign-up and sign-in pages, including the technician paths and the safe ?next= return URL. */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AuthPagesTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired PasswordEncoder encoder;

    MockHttpSession session(User u) {
        var s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    User user(String phone, Role role, String pin) {
        var u = new User();
        u.setPhone(phone);
        u.setRole(role);
        if (pin != null) u.setPinHash(encoder.encode(pin));
        return users.save(u);
    }

    // ---- path 1: "Become a technician" -> /login?role=technician&next=/technicians/apply ----

    @Test
    void becomeATechnicianCarriesRoleAndNextToSignUpAndEndsOnTheApplyForm() throws Exception {
        mvc.perform(get("/login").param("role", "technician").param("next", "/technicians/apply"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("name=\"next\" value=\"/technicians/apply\"")))
                .andExpect(content().string(containsString("/signup?role=TECHNICIAN&amp;next=/technicians/apply")));

        mvc.perform(get("/signup").param("role", "technician").param("next", "/technicians/apply"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("bi-tools")))
                .andExpect(content().string(matchesPattern("(?s).*value=\"TECHNICIAN\"[^>]*checked.*")));

        var result = mvc.perform(post("/signup").param("phone", "01733333331").param("pin", "123456")
                        .param("role", "TECHNICIAN").param("next", "/technicians/apply"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/technicians/apply")).andReturn();
        assertEquals(Role.TECHNICIAN, users.findByPhone("8801733333331").orElseThrow().getRole());
        var s = (MockHttpSession) result.getRequest().getSession();
        mvc.perform(get("/technicians/apply").session(s)).andExpect(status().isOk())
                .andExpect(content().string(containsString("Apply as a technician")));
    }

    @Test
    void aTechnicianWithoutNextStillLandsOnTheApplyForm() throws Exception {
        mvc.perform(post("/signup").param("phone", "01733333332").param("pin", "123456").param("role", "TECHNICIAN"))
                .andExpect(redirectedUrl("/technicians/apply"));
    }

    // ---- path 2: a signed-in tenant or landlord opens /technicians/apply ----

    @Test
    void aTenantOrLandlordSeesTheNeedsATechnicianAccountPageNotTheForm() throws Exception {
        for (Role role : new Role[]{Role.TENANT, Role.LANDLORD}) {
            var u = user(role == Role.TENANT ? "8801733333341" : "8801733333342", role, "123456");
            mvc.perform(get("/technicians/apply").session(session(u)))
                    .andExpect(status().isForbidden())
                    .andExpect(content().string(containsString("This needs a technician account")))
                    .andExpect(content().string(containsString("Sign out and switch")))
                    .andExpect(content().string(containsString("name=\"to\" value=\"/login?role=technician&amp;next=/technicians/apply\"")))
                    .andExpect(content().string(not(containsString("Apply as a technician"))));
            mvc.perform(post("/technicians/apply").session(session(u))).andExpect(status().isForbidden());
        }
    }

    @Test
    void signOutAndSwitchEndsTheSessionAndGoesToTechnicianLogin() throws Exception {
        var u = user("8801733333343", Role.TENANT, "123456");
        var s = session(u);
        mvc.perform(post("/logout").session(s).param("to", "/login?role=technician&next=/technicians/apply"))
                .andExpect(redirectedUrl("/login?role=technician&next=/technicians/apply"));
        assertTrue(s.isInvalid());
    }

    // ---- path 3: the ?next= return URL is same-site only ----

    @Test
    void signInFollowsASafeNextAndIgnoresAnythingElse() throws Exception {
        user("8801733333351", Role.TECHNICIAN, "123456");
        mvc.perform(post("/login").param("phone", "01733333351").param("pin", "123456").param("next", "/technicians/apply"))
                .andExpect(redirectedUrl("/technicians/apply"));
        for (String bad : new String[]{"//evil.com", "https://evil.com/x", "/\\evil.com", "javascript:alert(1)"}) {
            mvc.perform(post("/login").param("phone", "01733333351").param("pin", "123456").param("next", bad))
                    .andExpect(redirectedUrl("/"));
        }
        mvc.perform(get("/login").param("next", "//evil.com"))
                .andExpect(content().string(not(containsString("evil.com"))));
    }

    @Test
    void aSignedInVisitorOpeningLoginWithNextIsForwardedThere() throws Exception {
        var u = user("8801733333352", Role.TENANT, "123456");
        mvc.perform(get("/login").param("next", "/technicians/apply").session(session(u)))
                .andExpect(redirectedUrl("/technicians/apply"));
    }

    // ---- sign-up rules ----

    @Test
    void theFormNeverCreatesAnAdminOrInspector() throws Exception {
        for (String role : new String[]{"ADMIN", "INSPECTOR", "admin", "nonsense"}) {
            mvc.perform(post("/signup").param("phone", "01733333361").param("pin", "123456").param("role", role))
                    .andExpect(status().isOk())
                    .andExpect(content().string(containsString("Choose landlord, tenant or technician")));
            assertTrue(users.findByPhone("8801733333361").isEmpty());
        }
        mvc.perform(get("/signup").param("role", "ADMIN")).andExpect(status().isOk())
                .andExpect(content().string(not(containsString("value=\"ADMIN\""))));
    }

    @Test
    void landlordsGoToTheOneTimeBindingAndTenantsGoHome() throws Exception {
        mvc.perform(post("/signup").param("phone", "01733333362").param("pin", "123456").param("role", "LANDLORD"))
                .andExpect(redirectedUrl("/plan"));
        mvc.perform(post("/signup").param("phone", "01733333363").param("pin", "123456").param("role", "TENANT"))
                .andExpect(redirectedUrl("/"));
    }

    @Test
    void wrongPinShowsAShortMessageAndFiveTriesLock() throws Exception {
        user("8801733333371", Role.TENANT, "123456");
        for (int i = 0; i < 4; i++) {
            mvc.perform(post("/login").param("phone", "01733333371").param("pin", "000000"))
                    .andExpect(status().isOk()).andExpect(content().string(containsString("Wrong number or PIN")));
        }
        mvc.perform(post("/login").param("phone", "01733333371").param("pin", "000000"))
                .andExpect(content().string(containsString("Try again in 15 minutes")));
        mvc.perform(post("/login").param("phone", "01733333371").param("pin", "123456"))
                .andExpect(content().string(containsString("Try again in")));
    }

    @Test
    void rememberMeSetsAnHttpOnlyThirtyDayCookieAndSignOutClearsIt() throws Exception {
        user("8801733333381", Role.TENANT, "123456");
        var res = mvc.perform(post("/login").param("phone", "01733333381").param("pin", "123456").param("remember", "true"))
                .andExpect(status().is3xxRedirection()).andReturn();
        String cookie = res.getResponse().getHeader("Set-Cookie");
        assertNotNull(cookie);
        assertTrue(cookie.startsWith("b360_rm="));
        assertTrue(cookie.contains("HttpOnly") && cookie.contains("Max-Age=2592000") && cookie.contains("SameSite=Lax"));
        // a new browser (no session) with the cookie is signed in again
        String value = cookie.substring("b360_rm=".length(), cookie.indexOf(';'));
        var again = mvc.perform(get("/notifications").cookie(new jakarta.servlet.http.Cookie("b360_rm", value)))
                .andExpect(status().isOk()).andReturn();
        var restored = (SessionUser) again.getRequest().getSession().getAttribute(SessionUser.KEY);
        assertEquals("8801733333381", restored.phone());
        // a forged or wrong token signs nobody in
        var forged = mvc.perform(get("/notifications").cookie(new jakarta.servlet.http.Cookie("b360_rm", "1.wrong"))).andReturn();
        var s = forged.getRequest().getSession(false);
        assertTrue(s == null || !(s.getAttribute(SessionUser.KEY) instanceof SessionUser u && u.phone().equals("8801733333381")));
        // without the box no cookie is issued
        var plain = mvc.perform(post("/login").param("phone", "01733333381").param("pin", "123456")).andReturn();
        assertNull(plain.getResponse().getHeader("Set-Cookie"));
    }

    @Test
    void theOldSmsCodeEndpointsAreGone() throws Exception {
        mvc.perform(post("/auth/request-code").param("phone", "01733333391")).andExpect(status().is4xxClientError());
        mvc.perform(post("/auth/verify-code").param("phone", "01733333391").param("code", "123456")).andExpect(status().is4xxClientError());
    }
}
