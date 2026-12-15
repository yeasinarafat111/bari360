package com.southpawn.bari360;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class BuildingPagesTest {
    @Autowired MockMvc mvc;

    @Test
    void flow() throws Exception {
        mvc.perform(get("/")).andExpect(status().isOk());
        mvc.perform(get("/building/new")).andExpect(status().isOk());
        mvc.perform(post("/building").param("name", "Test Bari").param("lat", "23.8").param("lng", "90.4"))
                .andExpect(status().isOk()).andExpect(content().string(org.hamcrest.Matchers.containsString("Test Bari")));
        mvc.perform(get("/building")).andExpect(status().is3xxRedirection());
        mvc.perform(get("/find?code=00000000")).andExpect(status().isOk());
        mvc.perform(get("/technicians")).andExpect(status().isOk());
    }
}
