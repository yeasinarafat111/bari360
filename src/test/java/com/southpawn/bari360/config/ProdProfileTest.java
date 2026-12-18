package com.southpawn.bari360.config;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.seed.DemoDataSeeder;
import com.southpawn.bari360.web.CurrentUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

/** Starts the real prod profile (against in-memory H2 instead of PostgreSQL) and checks dev-only pieces are gone. */
@SpringBootTest(properties = {
        "DB_URL=jdbc:h2:mem:prodtest;DB_CLOSE_DELAY=-1", "DB_USER=sa", "DB_PASSWORD=x",
        "APPLINK_APP_ID=APP_TEST", "APPLINK_PASSWORD=test-password", "APPLINK_BASE_URL=http://127.0.0.1:1",
        "APP_BASE_URL=https://bari360.example"})
@ActiveProfiles("prod")
@AutoConfigureMockMvc
class ProdProfileTest {

    @Autowired ApplicationContext context;
    @Autowired MockMvc mvc;
    @Autowired CurrentUser currentUser;

    @Test
    void devOnlyBeansAreAbsent() {
        assertEquals(0, context.getBeanNamesForType(DemoDataSeeder.class).length);
        assertEquals(0, context.getBeanNamesForType(com.southpawn.bari360.seed.ProdDemoSeeder.class).length); // opt-in only
    }

    @Test
    void thereIsNoFakeDevLandlord() {
        assertTrue(currentUser.get(new MockHttpSession()).isEmpty());
    }

    @Test
    void h2ConsoleIsOffAndTheLandlordPlanCheckIsOn() throws Exception {
        mvc.perform(get("/h2-console")).andExpect(status().isNotFound());
        mvc.perform(get("/building")).andExpect(redirectedUrl("/login"));
    }

    @Test
    void signedOutVisitorsAreSentToSignInWithTheRightRoleAndReturnPath() throws Exception {
        mvc.perform(get("/technicians/apply")).andExpect(redirectedUrl("/login?role=technician&next=/technicians/apply"));
        mvc.perform(get("/notifications")).andExpect(redirectedUrl("/login"));
        mvc.perform(get("/login")).andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("Try the demo"))));
    }

    @Test
    void onlyHealthIsExposedByActuator() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("UP"));
        for (String path : new String[]{"/actuator", "/actuator/env", "/actuator/info", "/actuator/beans", "/actuator/metrics"}) {
            mvc.perform(get(path)).andExpect(status().isNotFound());
        }
    }
}
