package com.southpawn.bari360.sms;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.southpawn.bari360.applink.dto.SmsReceive;
import com.southpawn.bari360.config.AppProperties;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class SmsReceiveControllerTest {

    @Autowired MockMvc mvc;
    @Autowired AppProperties props;
    @MockitoBean SmsCommandService commands;
    @Autowired @org.springframework.beans.factory.annotation.Qualifier("callbackExecutor")
    org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor executor;

    @Test
    void anInboundSmsIsPassedToTheCommandServiceAndAcknowledged() throws Exception {
        String body = "{\"version\":\"1.0\",\"applicationId\":\"" + props.appId() + "\",\"sourceAddress\":\"tel:8801712345678\","
                + "\"message\":\"Bari360 CODE\",\"requestId\":\"22607072011552911\",\"encoding\":\"0\"}";
        mvc.perform(post("/sms/receive").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.statusCode").value("S1000"));

        com.southpawn.bari360.applink.CallbackExecutorSupport.drain(executor);
        var captor = ArgumentCaptor.forClass(SmsReceive.class);
        verify(commands).handle(captor.capture());
        org.junit.jupiter.api.Assertions.assertEquals("tel:8801712345678", captor.getValue().sourceAddress());
        org.junit.jupiter.api.Assertions.assertEquals("Bari360 CODE", captor.getValue().message());
        org.junit.jupiter.api.Assertions.assertEquals("22607072011552911", captor.getValue().requestId());
    }

    @Test
    void aWrongApplicationIdIsAcknowledgedButNothingRuns() throws Exception {
        mvc.perform(post("/sms/receive").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"applicationId\":\"APP_OTHER\",\"sourceAddress\":\"tel:8801712345678\",\"message\":\"bari360 code\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.statusCode").value("S1000"));
        com.southpawn.bari360.applink.CallbackExecutorSupport.drain(executor);
        verify(commands, never()).handle(any());
    }

    @Test
    void aBodylessCallbackIsStillAcknowledged() throws Exception {
        mvc.perform(post("/sms/receive")).andExpect(status().isOk());
        com.southpawn.bari360.applink.CallbackExecutorSupport.drain(executor);
        verify(commands, never()).handle(any());
    }
}
