package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.southpawn.bari360.applink.dto.SubscriptionNotification;
import com.southpawn.bari360.auth.Role;
import com.southpawn.bari360.auth.User;
import com.southpawn.bari360.auth.UserRepository;
import com.southpawn.bari360.config.AppProperties;
import com.southpawn.bari360.sms.SmsCommandService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

@SpringBootTest
@AutoConfigureMockMvc
class ApplinkCallbackControllerTest {

    @Autowired MockMvc mvc;
    @Autowired AppProperties props;
    @Autowired UserRepository users;
    @Autowired SubscriptionRepository subscriptions;
    @Autowired CallbackEventRepository events;
    @MockitoSpyBean SubscriptionNotificationService notifications;
    @MockitoBean SmsCommandService smsCommands;
    @Autowired @Qualifier("callbackExecutor") ThreadPoolTaskExecutor executor;

    String notify(String appId, String password, String phone, String status) {
        return "{\"applicationId\":" + (appId == null ? "null" : "\"" + appId + "\"")
                + ",\"password\":" + (password == null ? "null" : "\"" + password + "\"")
                + ",\"subscriberId\":\"tel:" + phone + "\",\"status\":\"" + status
                + "\",\"timeStamp\":\"20261215160000\",\"frequency\":\"daily\",\"version\":\"1.0\"}";
    }

    /** Posts the body; the answer is checked by the caller, and the background work is finished before this returns. */
    ResultActions json(String path, String body) throws Exception {
        var result = mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body));
        CallbackExecutorSupport.drain(executor);
        return result;
    }

    static void assertAck(ResultActions r) throws Exception {
        r.andExpect(status().isOk()).andExpect(jsonPath("$.statusCode").value("S1000"))
                .andExpect(jsonPath("$.statusDetail").value("Success"));
    }

    Long landlord(String phone) {
        var u = new User();
        u.setPhone(phone);
        u.setSubscriberId("tel:" + phone); // matched on the subscriberId, never on the phone
        u.setRole(Role.LANDLORD);
        return users.save(u).getId();
    }

    @Test
    void wrongOrMissingCredentialsAreAcknowledgedButChangeNothing() throws Exception {
        Long id = landlord("8801700000001");
        for (String body : new String[]{
                notify(null, null, "8801700000001", "REGISTERED"),
                notify(props.appId(), "wrong", "8801700000001", "REGISTERED"),
                notify("APP_OTHER", props.password(), "8801700000001", "REGISTERED")}) {
            assertAck(json("/subscription/notify", body));
        }
        assertAck(mvc.perform(post("/subscription/notify")));
        CallbackExecutorSupport.drain(executor);
        assertTrue(subscriptions.findById(id).isEmpty());
        verify(notifications, never()).apply(any());
    }

    @Test
    void validNotifyUpsertsTheMirrorAndNeverLogsThePassword() throws Exception {
        Long id = landlord("8801700000002");
        var logger = (Logger) LoggerFactory.getLogger(ApplinkCallbackService.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertAck(json("/subscription/notify", notify(props.appId(), props.password(), "8801700000002", "REGISTERED")));
        } finally {
            logger.detachAppender(appender);
        }
        var sub = subscriptions.findById(id).orElseThrow();
        assertEquals("REGISTERED", sub.getStatus());
        assertEquals("tel:8801700000002", sub.getSubscriberId());
        assertNotNull(sub.getLastChargedAt());
        assertNotNull(sub.getLastConfirmedAt());
        assertFalse(appender.list.isEmpty());
        appender.list.forEach(e -> {
            assertFalse(e.getFormattedMessage().contains(props.password()));
            assertFalse(e.getFormattedMessage().contains("8801700000002")); // masked to ***002
        });
    }

    @Test
    void duplicateNotifyDeliveryIsAcknowledgedButAppliedOnce() throws Exception {
        landlord("8801700000003");
        String body = notify(props.appId(), props.password(), "8801700000003", "REGISTERED");
        assertAck(json("/subscription/notify", body));
        assertAck(json("/subscription/notify", body));
        verify(notifications, times(1)).apply(any(SubscriptionNotification.class));
    }

    @Test
    void duplicateSmsReceiveDeliveryIsAcknowledgedButHandledOnce() throws Exception {
        String body = "{\"applicationId\":\"" + props.appId() + "\",\"sourceAddress\":\"tel:8801712345678\","
                + "\"message\":\"bari360 code\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
        assertAck(json("/sms/receive", body));
        assertAck(json("/sms/receive", body));
        verify(smsCommands, times(1)).handle(any());
    }

    @Test
    void duplicateDeliveryReportIsAcknowledgedAndRecordedOnce() throws Exception {
        String reqId = "rep-" + UUID.randomUUID();
        String body = "{\"requestId\":\"" + reqId + "\",\"deliveryStatus\":\"DeliveredToTerminal\","
                + "\"destinationAddress\":\"tel:8801712345678\",\"timeStamp\":\"20261215160000\"}";
        assertAck(json("/sms/report", body));
        assertAck(json("/sms/report", body));
        assertTrue(events.findByDedupeKey("sms-report:" + reqId + ":DeliveredToTerminal").isPresent());
        // a different status for the same message is a new event
        assertAck(json("/sms/report", body.replace("DeliveredToTerminal", "DeliveryUncertain")));
        assertTrue(events.findByDedupeKey("sms-report:" + reqId + ":DeliveryUncertain").isPresent());
    }

    @Test
    void malformedBodiesAreAcknowledgedNotFailed() throws Exception {
        for (String path : new String[]{"/sms/report", "/sms/receive", "/subscription/notify"}) {
            assertAck(json(path, "{not json"));
            assertAck(json(path, "[1,2,3]"));
            assertAck(json(path, "{\"applicationId\":\"" + props.appId() + "\"}")); // valid JSON, missing fields
            assertAck(mvc.perform(post(path).contentType(MediaType.TEXT_PLAIN).content("hello")));
            assertAck(mvc.perform(post(path)));
        }
        CallbackExecutorSupport.drain(executor);
        verify(smsCommands, never()).handle(any());
    }

    @Test
    void invalidFieldsAreDiscardedWithoutProcessing() throws Exception {
        assertAck(json("/sms/receive", "{\"applicationId\":\"" + props.appId() + "\",\"sourceAddress\":\"<not an address>\",\"message\":\"x\"}"));
        landlord("8801700000004");
        assertAck(json("/subscription/notify", notify(props.appId(), props.password(), "8801700000004", "<script>")));
        verify(smsCommands, never()).handle(any());
        verify(notifications, never()).apply(any());
    }

    @Test
    void aBodyThatCannotBeParsedNeverLeaksIntoTheLog() throws Exception {
        var logger = (Logger) LoggerFactory.getLogger(CallbackExceptionAdvice.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            assertAck(json("/subscription/notify", "{\"password\":\"" + props.password() + "\", oops"));
        } finally {
            logger.detachAppender(appender);
        }
        assertFalse(appender.list.isEmpty());
        appender.list.forEach(e -> assertFalse(e.getFormattedMessage().contains(props.password())));
    }

    @Test
    void theAnswerGoesOutBeforeTheWorkIsDone() throws Exception {
        var started = new java.util.concurrent.CountDownLatch(1);
        var release = new java.util.concurrent.CountDownLatch(1);
        doAnswer(i -> {
            started.countDown();
            release.await(10, java.util.concurrent.TimeUnit.SECONDS); // the handler is slow
            return null;
        }).when(smsCommands).handle(any());
        try {
            String body = "{\"applicationId\":\"" + props.appId() + "\",\"sourceAddress\":\"tel:8801712345678\","
                    + "\"message\":\"bari360 code\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
            assertAck(mvc.perform(post("/sms/receive").contentType(MediaType.APPLICATION_JSON).content(body)));
            assertTrue(started.await(5, java.util.concurrent.TimeUnit.SECONDS)); // work began in the background...
            assertEquals(1, release.getCount()); // ...and is still blocked, yet the HTTP answer already came back
        } finally {
            release.countDown();
            CallbackExecutorSupport.drain(executor);
        }
        verify(smsCommands, times(1)).handle(any());
    }

    @Test
    void aCrashInTheWorkNeverReachesApplink() throws Exception {
        doThrow(new IllegalStateException("boom")).when(smsCommands).handle(any());
        String body = "{\"applicationId\":\"" + props.appId() + "\",\"sourceAddress\":\"tel:8801712345678\","
                + "\"message\":\"bari360 code\",\"requestId\":\"" + UUID.randomUUID() + "\"}";
        assertAck(json("/sms/receive", body));
        verify(smsCommands).handle(any());
    }
}
