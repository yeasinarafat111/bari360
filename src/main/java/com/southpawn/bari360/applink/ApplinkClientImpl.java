package com.southpawn.bari360.applink;

import com.southpawn.bari360.applink.dto.*;
import com.southpawn.bari360.config.AppProperties;
import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/** RestClient implementation. Success is decided by statusCode (S1000), never by HTTP 200. Never logs the body (it holds the password). */
@Component
@org.springframework.context.annotation.Primary
public class ApplinkClientImpl implements ApplinkClient {

    private static final Logger log = LoggerFactory.getLogger(ApplinkClientImpl.class);
    private static final String OK = ApplinkCodes.OK;
    private static final String FAILED = ApplinkCodes.CLIENT_ERROR;

    /** Explicit timeouts on every outbound call: give up connecting after 5 s and waiting for an answer after 15 s. */
    static final int CONNECT_TIMEOUT_MS = 5_000;
    static final int READ_TIMEOUT_MS = 15_000;

    private final AppProperties props;
    private final RestClient http;
    private final RetryPolicy retry;

    @Autowired
    public ApplinkClientImpl(AppProperties props) {
        this(props, RetryPolicy.standard());
    }

    ApplinkClientImpl(AppProperties props, RetryPolicy retry) {
        this.props = props;
        this.retry = retry;
        var rf = new SimpleClientHttpRequestFactory();
        rf.setConnectTimeout(CONNECT_TIMEOUT_MS);
        rf.setReadTimeout(READ_TIMEOUT_MS);
        this.http = RestClient.builder().baseUrl(props.baseUrl()).requestFactory(rf)
                .defaultHeader("Content-Type", "application/json;charset=utf-8")
                .defaultHeader("Accept", MediaType.APPLICATION_JSON_VALUE).build();
    }

    private <T> T post(String path, Object body, Class<T> type) {
        return http.post().uri(path).body(body).retrieve().body(type);
    }

    /** Any I/O failure or a 5xx: safe to repeat for calls that only read or can be repeated with the same reference. */
    private static boolean transport(RuntimeException e) {
        return e instanceof ResourceAccessException || e instanceof HttpServerErrorException;
    }

    /** The request never reached Applink, so repeating it cannot send a second SMS. */
    private static boolean connectFailure(RuntimeException e) {
        if (!(e instanceof ResourceAccessException)) return false;
        Throwable c = e.getCause();
        return c instanceof ConnectException
                || (c instanceof SocketTimeoutException && String.valueOf(c.getMessage()).startsWith("Connect timed out"));
    }

    private static String tel(String msisdn) {
        return msisdn.startsWith("tel:") ? msisdn : "tel:" + msisdn;
    }

    @Override
    public String sendSms(String msisdn, String message) {
        try {
            var body = new SmsSendRequest("1.0", props.appId(), props.password(), message, List.of(tel(msisdn)));
            // A lost answer could mean the SMS was sent, so only a failed connect or a transient code is retried.
            var r = retry.call(() -> post("/sms/send", body, SmsSendResponse.class), SmsSendResponse::statusCode,
                    ApplinkClientImpl::connectFailure);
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
            // Never retried: a second request would send the subscriber a second OTP.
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
            var body = new OtpVerifyRequest(props.appId(), props.password(), referenceNo, otp);
            // Same referenceNo every time, so repeating a verify is safe.
            var r = retry.call(() -> post("/otp/verify", body, OtpVerifyResponse.class), OtpVerifyResponse::statusCode,
                    ApplinkClientImpl::transport);
            String code = r == null || r.statusCode() == null ? FAILED : r.statusCode();
            log.info("otp/verify status={}", code);
            return new OtpVerifyResult(code, r == null ? null : r.subscriptionStatus(), r == null ? null : r.subscriberId());
        } catch (Exception e) {
            log.warn("otp/verify failed: {}", e.getClass().getSimpleName());
            return new OtpVerifyResult(FAILED, null);
        }
    }

    @Override
    public String getSubscriberChargingInfo(String msisdn) {
        try {
            var body = new ChargingInfoRequest(props.appId(), props.password(), List.of(tel(msisdn)));
            var r = retry.call(() -> post("/subscription/getSubscriberChargingInfo", body, ChargingInfoResponse.class),
                    ChargingInfoResponse::statusCode, ApplinkClientImpl::transport);
            log.info("chargingInfo status={}", r == null ? null : r.statusCode());
            if (r == null || !OK.equals(r.statusCode()) || r.destinationResponses() == null
                    || r.destinationResponses().isEmpty()) return null;
            return r.destinationResponses().get(0).subscriptionStatus();
        } catch (Exception e) {
            log.warn("chargingInfo failed: {}", e.getClass().getSimpleName());
            return null;
        }
    }

    @Override
    public SubscriptionActionResult unsubscribe(String msisdn) {
        try {
            var body = new SubscriptionActionRequest(props.appId(), props.password(), tel(msisdn), "0");
            // Unregistering twice ends in the same state, so transport errors and transient codes may be retried.
            var r = retry.call(() -> post("/subscription/send", body, SubscriptionActionResponse.class),
                    SubscriptionActionResponse::statusCode, ApplinkClientImpl::transport);
            String code = r == null || r.statusCode() == null ? FAILED : r.statusCode();
            log.info("subscription/send action=0 status={}", code);
            return new SubscriptionActionResult(code, r == null ? null : r.subscriptionStatus());
        } catch (Exception e) {
            log.warn("subscription/send failed: {}", e.getClass().getSimpleName());
            return new SubscriptionActionResult(FAILED, null);
        }
    }
}
