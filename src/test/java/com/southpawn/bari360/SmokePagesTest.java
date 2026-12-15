package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.building.Building;
import com.southpawn.bari360.building.BuildingRepository;
import com.southpawn.bari360.technician.Technician;
import com.southpawn.bari360.technician.TechnicianRepository;
import jakarta.servlet.RequestDispatcher;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/** Smoke test: every public, role, error and PWA route returns 200 or redirect, never 500. */
@SpringBootTest
@AutoConfigureMockMvc
class SmokePagesTest {
    @Autowired MockMvc mvc;
    @Autowired UserRepository users;
    @Autowired BuildingRepository buildings;
    @Autowired TechnicianRepository technicians;

    private MockHttpSession session(User u) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(u.getId(), u.getPhone(), u.getRole()));
        return s;
    }

    private void assertOkOrRedirect(String path, MockHttpSession session) throws Exception {
        var req = session != null ? get(path).session(session) : get(path);
        MvcResult res = mvc.perform(req).andReturn();
        int status = res.getResponse().getStatus();
        assertTrue((status == 200 || (status >= 300 && status < 400)),
                "Expected 200 or 3xx for " + path + " but got " + status);
        if (status == 200) {
            String html = res.getResponse().getContentAsString();
            assertTrue(html.contains(" - Bari360</title>"), "Missing page title on " + path);
            assertTrue(html.contains("manifest.webmanifest"), "Missing manifest link on " + path);
            assertTrue(html.contains("icon.svg"), "Missing favicon on " + path);
        }
    }

    @Test
    void pwaAssetsAreServed() throws Exception {
        mvc.perform(get("/manifest.webmanifest"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("\"Bari360\"")))
                .andExpect(content().string(containsString("#2C6A9E")))
                .andExpect(content().string(containsString("#F4F8FC")));
        mvc.perform(get("/sw.js"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/css/bari360.css")));
        mvc.perform(get("/icons/icon.svg")).andExpect(status().isOk());
        mvc.perform(get("/icons/icon-192.png")).andExpect(status().isOk());
        mvc.perform(get("/icons/icon-512.png")).andExpect(status().isOk());
    }

    @Test
    void errorPagesRenderWithLayout() throws Exception {
        mvc.perform(get("/error").accept(MediaType.TEXT_HTML).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 404))
                .andExpect(status().isNotFound())
                .andExpect(content().string(containsString("Page not found - Bari360")))
                .andExpect(content().string(containsString("Go home")));
        mvc.perform(get("/error").accept(MediaType.TEXT_HTML).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 403))
                .andExpect(status().isForbidden())
                .andExpect(content().string(containsString("Access denied - Bari360")))
                .andExpect(content().string(containsString("Go home")));
        mvc.perform(get("/error").accept(MediaType.TEXT_HTML).requestAttr(RequestDispatcher.ERROR_STATUS_CODE, 500))
                .andExpect(status().isInternalServerError())
                .andExpect(content().string(containsString("Something went wrong - Bari360")))
                .andExpect(content().string(containsString("Go home")));
    }

    @Test
    void allRoutesSmokeForEveryRole() throws Exception {
        Building demo = buildings.findAll().get(0);
        Technician tech = technicians.findAll().get(0);
        User landlord = users.findById(demo.getOwnerId()).orElseThrow();
        User tenant = users.findAll().stream().filter(u -> u.getRole() == Role.TENANT).findFirst().orElseThrow();
        User techUser = users.findById(tech.getUserId()).orElseThrow();

        List<String> routes = List.of(
                "/",
                "/login",
                "/find",
                "/find?code=" + demo.getBariCode(),
                "/technicians",
                "/technicians?trade=Plumber&area=Mirpur",
                "/technicians/" + tech.getId() + "/book",
                "/building",
                "/building/new",
                "/building/" + demo.getId(),
                "/tenancy/find",
                "/tenancy/find?q=" + demo.getBariCode(),
                "/tenancy/requests",
                "/me",
                "/jobs",
                "/plan",
                "/plan/blocked"
        );

        // Visitor (dev fallback landlord) + explicit sessions for every role
        for (MockHttpSession s : new MockHttpSession[]{null, session(landlord), session(tenant), session(techUser)}) {
            for (String route : routes) {
                if (s != null && route.equals("/building/" + demo.getId()) && s.getAttribute(SessionUser.KEY) instanceof SessionUser u
                        && u.role() == Role.LANDLORD && !u.id().equals(demo.getOwnerId())) {
                    continue;
                }
                assertOkOrRedirect(route, s);
            }
        }
    }
}
