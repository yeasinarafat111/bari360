package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.*;
import com.southpawn.bari360.technician.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TechnicianPagesTest {
    @Autowired MockMvc mvc;
    @Autowired TechnicianRepository technicians;
    @Autowired UserRepository users;

    private MockHttpSession session(Long id, String phone, Role role) {
        MockHttpSession s = new MockHttpSession();
        s.setAttribute(SessionUser.KEY, new SessionUser(id, phone, role));
        return s;
    }

    @Test
    void directoryAndFilters() throws Exception {
        mvc.perform(get("/technicians")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Verified")))
                .andExpect(content().string(containsString("Demo")));
        mvc.perform(get("/technicians").param("trade", "Plumber").param("area", "Mirpur"))
                .andExpect(content().string(containsString("Demo Rahim")))
                .andExpect(content().string(not(containsString("Demo Karim"))));
        mvc.perform(get("/technicians").param("trade", "Solar").param("area", "Mirpur"))
                .andExpect(content().string(containsString("No technicians found")));
    }

    @Test
    void bookAndSeeJobs() throws Exception {
        Technician t = technicians.findAll().get(0);
        MockHttpSession tenantSession = session(9001L, "8801911000009", Role.TENANT);
        mvc.perform(get("/technicians/" + t.getId() + "/book").session(tenantSession)).andExpect(status().isOk());
        mvc.perform(get("/technicians/" + t.getId() + "/book").session(session(9002L, "x", Role.TECHNICIAN)))
                .andExpect(redirectedUrl("/login"));
        mvc.perform(post("/technicians/" + t.getId() + "/book").param("description", " ").session(tenantSession))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Tell the technician")));
        mvc.perform(post("/technicians/" + t.getId() + "/book").param("description", "Kitchen tap is leaking").session(tenantSession))
                .andExpect(status().isOk()).andExpect(content().string(containsString("Booking sent")));
        mvc.perform(get("/jobs").session(tenantSession))
                .andExpect(content().string(containsString("Kitchen tap is leaking")))
                .andExpect(content().string(containsString("Requested")));

        User techUser = users.findById(t.getUserId()).orElseThrow();
        mvc.perform(get("/jobs").session(session(techUser.getId(), techUser.getPhone(), Role.TECHNICIAN)))
                .andExpect(content().string(containsString("Kitchen tap is leaking")));
        mvc.perform(get("/jobs").session(session(9003L, "y", Role.TENANT))).andExpect(content().string(containsString("No jobs yet")));
        mvc.perform(get("/technicians/99999/book").session(tenantSession)).andExpect(redirectedUrl("/technicians"));
    }
}
