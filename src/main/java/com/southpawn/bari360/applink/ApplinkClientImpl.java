package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.*;
import com.southpawn.bari360.config.AppProperties;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** RestClient implementation. Success is decided by statusCode (S1000), never by HTTP 200. Never logs the body (it holds the password). */
@Component
public class ApplinkClientImpl implements ApplinkClient {

    private static final Logger log = LoggerFactory.getLogger(ApplinkClientImpl.class);
    private static final String OK = ApplinkCodes.OK;
    private static final String FAILED = ApplinkCodes.CLIENT_ERROR;

    private final AppProperties props;
    private final RestClient http;

    public ApplinkClientImpl(AppProperties props) {
        this.props = props;
        var rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(5_000);
        rf.setReadTimeout(15_000);
        this.http = RestClient.builder().baseUrl(props.baseUrl()).requestFactory(rf)
                .defaultHeader("Content-Type", "application/json;charset=utf-8")
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE).build();
    }

    private <T> T post(String path, Object body, Class<T> type) {
        return http.post().uri(path).body(body).retrieve().body(type);
    }

    private static String tel(String msisdn) {
        return msisdn.startsWith("tel:") ? msisdn : "tel:" + msisdn;
    }

    @Override
    public String sendSms(String msisdn, String message) {
        try {
            var r = post("/sms/send", new SmsSendRequest("1.0", props.appId(), props.password(), message,
                    List.of(tel(msisdn))), SmsSendResponse.class);
            String code = r == null || r.statusCode() == null ? FAILED : r.statusCode();
            if (OK.equals(code) && r.destinationResponses() != null) { // partial failures: check each recipient
                for (var d : r.destinationResponses()) {
                    if (d.statusCode() != null && !OK.equals(d.statusCode())) code = d.statusCode();
                }
            }
            log.info("sms/send status={} requestId={}", code, r == null ? null : r.requestId());
            return code;
        } catch (Exception e) {
            log.warn("sms/send failed: {}", e.getClass().getSimpleName());
            return FAILED;
        }
    }

    @Override
    public OtpRequestResult requestOtp(String msisdn) {
        try {
            var r = post("/otp/request", new OtpRequest(props.appId(), props.password(), tel(msisdn)), OtpResponse.class);
            String code = r == null || r.statusCode() == null ? FAILED : r.statusCode();
            log.info("otp/request status={}", code);
            return new OtpRequestResult(code, OK.equals(code) ? r.referenceNo() : null);
        } catch (Exception e) {
            log.warn("otp/request failed: {}", e.getClass().getSimpleName());
            return new OtpRequestResult(FAILED, null);
        }
    }

    @Override
    public OtpVerifyResult verifyOtp(String referenceNo, String otp) {
        try {
            var r = post("/otp/verify", new OtpVerifyRequest(props.appId(), props.password(), referenceNo, otp),
                    OtpVerifyResponse.class);
            String code = r == null || r.statusCode() == null ? FAILED : r.statusCode();
            log.info("otp/verify status={}", code);
            return new OtpVerifyResult(code, r == null ? null : r.subscriptionStatus());
        } catch (Exception e) {
            log.warn("otp/verify failed: {}", e.getClass().getSimpleName());
            return new OtpVerifyResult(FAILED, null);
        }
    }

    @Override
    public String getSubscriberChargingInfo(String msisdn) {
        try {
            var r = post("/subscription/getSubscriberChargingInfo",
                    new ChargingInfoRequest(props.appId(), props.password(), List.of(tel(msisdn))),
                    ChargingInfoResponse.class);
            log.info("chargingInfo status={}", r == null ? null : r.statusCode());
            if (r == null || !OK.equals(r.statusCode()) || r.destinationResponses() == null
                    || r.destinationResponses().isEmpty()) return null;
            return r.destinationResponses().get(0).subscriptionStatus();
        } catch (Exception e) {
            log.warn("chargingInfo failed: {}", e.getClass().getSimpleName());
            return null;
        }
    }
}
