package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SupportNotConfiguredTest {

    @Autowired MockMvc mvc;

    @Test
    void withoutSupportSettingsThePageStillWorksAndSaysSo() throws Exception {
        mvc.perform(get("/support")).andExpect(status().isOk())
                .andExpect(content().string(containsString("Support details coming soon")));
    }
}
