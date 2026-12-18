package com.southpawn.bari360;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(properties = {"bari360.support.phone=01700000000", "bari360.support.email=help@bari360.example"})
@AutoConfigureMockMvc
class LegalPagesTest {

    @Autowired MockMvc mvc;

    @Test
    void termsPrivacyAndSupportArePublic() throws Exception {
        for (String path : new String[]{"/terms", "/privacy", "/support"}) {
            mvc.perform(get(path)).andExpect(status().isOk())
                    .andExpect(content().string(containsString(" - Bari360</title>")));
        }
    }

    @Test
    void termsStateThePriceAndHowToStop() throws Exception {
        mvc.perform(get("/terms"))
                .andExpect(content().string(containsString("BDT 3 per day")))
                .andExpect(content().string(containsString("bari360 unsub")))
                .andExpect(content().string(containsString("bari360 stop")));
    }

    @Test
    void privacyListsWhatIsStoredAndHowToDelete() throws Exception {
        mvc.perform(get("/privacy"))
                .andExpect(content().string(containsString("GPS point")))
                .andExpect(content().string(containsString("Rent records")))
                .andExpect(content().string(containsString("Uploads")))
                .andExpect(content().string(containsString("How to delete it")))
                .andExpect(content().string(containsString("help@bari360.example")));
    }

    @Test
    void supportShowsThePhoneAndEmailFromConfig() throws Exception {
        mvc.perform(get("/support"))
                .andExpect(content().string(containsString("href=\"tel:01700000000\"")))
                .andExpect(content().string(containsString("href=\"mailto:help@bari360.example\"")));
    }

    @Test
    void everyPageHasTheFooterLinks() throws Exception {
        for (String path : new String[]{"/", "/login", "/terms", "/plan", "/technicians"}) {
            mvc.perform(get(path)).andExpect(content().string(containsString("href=\"/terms\"")))
                    .andExpect(content().string(containsString("href=\"/privacy\"")))
                    .andExpect(content().string(containsString("href=\"/support\"")));
        }
    }

    @Test
    void theConsentBoxLinksToTermsAndPrivacy() throws Exception {
        mvc.perform(get("/plan"))
                .andExpect(content().string(containsString("accept the <a href=\"/terms\">Terms</a>")))
                .andExpect(content().string(containsString("href=\"/privacy\">Privacy policy</a>")));
    }
}
