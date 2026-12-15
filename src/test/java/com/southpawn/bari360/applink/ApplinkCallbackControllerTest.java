package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class ApplinkCallbackControllerTest {

    @Autowired MockMvc mvc;
    @Autowired AppProperties props;
    @Autowired UserRepository users;
    @Autowired SubscriptionRepository subscriptions;

    String notify(String appId, String password, String phone, String status) {
        return "{\"applicationId\":" + (appId == null ? "null" : "\"" + appId + "\"")
                + ",\"password\":" + (password == null ? "null" : "\"" + password + "\"")
                + ",\"subscriberId\":\"tel:" + phone + "\",\"status\":\"" + status
                + "\",\"timeStamp\":\"20261215160000\",\"frequency\":\"daily\",\"version\":\"1.0\"}";
    }

    @Test
    void notifyWithoutOrWithWrongCredentialsIs401() throws Exception {
        for (String body : new String[]{
                notify(null, null, "8801700000001", "REGISTERED"),
                notify(props.appId(), "wrong", "8801700000001", "REGISTERED"),
                notify("APP_OTHER", props.password(), "8801700000001", "REGISTERED")}) {
            mvc.perform(post("/subscription/notify").contentType(MediaType.APPLICATION_JSON).content(body))
                    .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.statusCode").value("E1313"));
        }
        mvc.perform(post("/subscription/notify")).andExpect(status().isUnauthorized());
    }

    @Test
    void notifyWithRightCredentialsUpsertsTheSubscriptionAndNeverLogsTheBody() throws Exception {
        var u = new User();
        u.setPhone("8801700000002");
        u.setRole(Role.LANDLORD);
        Long id = users.save(u).getId();

        var logger = (Logger) LoggerFactory.getLogger(ApplinkCallbackController.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            mvc.perform(post("/subscription/notify").contentType(MediaType.APPLICATION_JSON)
                            .content(notify(props.appId(), props.password(), "8801700000002", "REGISTERED")))
                    .andExpect(status().isOk()).andExpect(jsonPath("$.statusCode").value("S1000"));
        } finally {
            logger.detachAppender(appender);
        }

        var sub = subscriptions.findById(id).orElseThrow();
        assertEquals("REGISTERED", sub.getStatus());
        assertEquals("8801700000002", sub.getSubscriberId());
        assertNotNull(sub.getLastChargedAt());
        assertFalse(appender.list.isEmpty());
        appender.list.forEach(e -> assertFalse(e.getFormattedMessage().contains(props.password())));
    }

    @Test
    void smsCallbacksRejectOnlyAWrongApplicationId() throws Exception {
        for (String path : new String[]{"/sms/report", "/sms/receive"}) {
            mvc.perform(post(path)).andExpect(status().isOk());
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"message\":\"hi\"}"))
                    .andExpect(status().isOk());
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON)
                            .content("{\"applicationId\":\"" + props.appId() + "\",\"deliveryStatus\":\"DeliveredToTerminal\"}"))
                    .andExpect(status().isOk());
            mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{\"applicationId\":\"APP_OTHER\"}"))
                    .andExpect(status().isUnauthorized());
        }
    }
}
