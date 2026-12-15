package com.southpawn.bari360.web;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.SessionUser;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class BuildingPlanBadgeTest {

    @Autowired MockMvc mvc;

    @Test
    void myBuildingShowsThePlanStatusAndALinkToThePlanPage() throws Exception {
        var landlord = new SessionUser(41L, "8801700000041", Role.LANDLORD);
        mvc.perform(post("/building").param("name", "Plan Badge Villa").param("lat", "23.8").param("lng", "90.4")
                .sessionAttr(SessionUser.KEY, landlord)).andExpect(status().isOk());
        var detail = mvc.perform(get("/building").sessionAttr(SessionUser.KEY, landlord)).andReturn().getResponse().getRedirectedUrl();

        mvc.perform(get(detail).sessionAttr(SessionUser.KEY, landlord))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("No plan yet")))
                .andExpect(content().string(containsString("href=\"/plan\"")));
    }
}
