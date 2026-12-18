package com.southpawn.bari360.applink;

import static org.junit.jupiter.api.Assertions.*;

import com.southpawn.bari360.config.AppProperties;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** Runs the real client against a tiny in-process HTTP server whose answers the test scripts. */
class ApplinkClientRetryTest {

    HttpServer server;
    final AtomicInteger calls = new AtomicInteger();
    final List<String> responses = new ArrayList<>(); // one body per call; the last repeats
    final List<Duration> sleeps = new ArrayList<>();
    int httpStatus = 200;
    ApplinkClient client;

    @BeforeEach
    void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/", ex -> {
            int n = calls.getAndIncrement();
            byte[] body = responses.get(Math.min(n, responses.size() - 1)).getBytes(StandardCharsets.UTF_8);
            ex.getResponseHeaders().add("Content-Type", "application/json");
            ex.sendResponseHeaders(httpStatus, body.length);
            ex.getResponseBody().write(body);
            ex.close();
        });
        server.start();
        client = clientFor("http://127.0.0.1:" + server.getAddress().getPort());
    }

    ApplinkClient clientFor(String base) {
        var policy = new RetryPolicy(3, Duration.ofMillis(300), Duration.ofSeconds(2), sleeps::add);
        return new ApplinkClientImpl(new AppProperties("APP_X", "pw", base), policy);
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    static String code(String c) {
        return "{\"statusCode\":\"" + c + "\",\"statusDetail\":\"d\"}";
    }

    @Test
    void aTransientCodeIsRetriedWithBackoffThenSucceeds() {
        responses.add(code("E1601"));
        responses.add("{\"statusCode\":\"S1000\",\"destinationResponses\":[{\"subscriptionStatus\":\"REGISTERED\",\"statusCode\":\"S1000\"}]}");
        assertEquals("REGISTERED", client.getSubscriberChargingInfo("8801712345678"));
        assertEquals(2, calls.get());
        assertEquals(1, sleeps.size());
        assertTrue(sleeps.get(0).toMillis() >= 300 && sleeps.get(0).toMillis() <= 2000);
    }

    @Test
    void retriesAreCappedAtThreeAttempts() {
        responses.add(code("E1601"));
        assertNull(client.getSubscriberChargingInfo("8801712345678"));
        assertEquals(3, calls.get());
        assertEquals(2, sleeps.size());
        assertTrue(sleeps.get(1).compareTo(sleeps.get(0)) >= 0 || sleeps.get(1).toMillis() >= 600); // backoff grows
    }

    @Test
    void permanentCodesAreNotRetried() {
        for (String c : new String[]{"E1313", "E1850", "E1851", "E1326"}) {
            calls.set(0);
            responses.clear();
            responses.add(code(c));
            assertEquals(c, client.verifyOtp("REF", "123456").statusCode());
            assertEquals(1, calls.get(), c);
        }
        assertTrue(sleeps.isEmpty());
    }

    @Test
    void anOtpRequestIsNeverRepeatedEvenOnATransientCode() {
        responses.add(code("E1603"));
        assertFalse(client.requestOtp("8801712345678").ok());
        assertEquals(1, calls.get());
    }

    @Test
    void aServerErrorOnAVerifyIsRetriedWithTheSameReference() {
        httpStatus = 503;
        responses.add("{}");
        assertFalse(client.verifyOtp("REF", "123456").ok());
        assertEquals(3, calls.get());
    }

    @Test
    void smsSendRetriesATransientCodeButNotAServerError() {
        responses.add(code("E1602"));
        responses.add("{\"statusCode\":\"S1000\",\"statusDetail\":\"ok\"}");
        assertEquals("S1000", client.sendSms("8801712345678", "hi"));
        assertEquals(2, calls.get());

        calls.set(0);
        responses.clear();
        responses.add("{}");
        httpStatus = 500; // the answer was lost: the SMS may have gone out, so do not send it again
        assertNotEquals("S1000", client.sendSms("8801712345678", "hi"));
        assertEquals(1, calls.get());
    }

    @Test
    void smsSendRetriesWhenTheConnectionIsRefused() throws Exception {
        int port = server.getAddress().getPort();
        server.stop(0);
        calls.set(0);
        var c = clientFor("http://127.0.0.1:" + port);
        assertNotEquals("S1000", c.sendSms("8801712345678", "hi"));
        assertEquals(2, sleeps.size()); // 3 attempts, 2 pauses
    }

    @Test
    void timeoutsAreExplicit() {
        assertEquals(5_000, ApplinkClientImpl.CONNECT_TIMEOUT_MS);
        assertEquals(15_000, ApplinkClientImpl.READ_TIMEOUT_MS);
    }

    @Test
    void unsubscribeSendsActionZeroAndReadsTheStatusIgnoringTheTrailingDot() {
        responses.add("{\"version\":\"1.0\",\"statusCode\":\"S1000\",\"statusDetail\":\"not registered\",\"subscriptionStatus\":\"UNREGISTERED.\"}");
        var r = client.unsubscribe("8801712345678");
        assertTrue(r.unregistered());
        assertEquals(1, calls.get());
    }

    @Test
    void unsubscribeThatLeavesThemRegisteredIsNotSuccess() {
        responses.add("{\"statusCode\":\"S1000\",\"statusDetail\":\"ok\",\"subscriptionStatus\":\"REGISTERED\"}");
        var r = client.unsubscribe("8801712345678");
        assertTrue(r.ok());
        assertFalse(r.unregistered());
    }

    @Test
    void unsubscribeIsRetriedOnATransientCodeAndFailsOnAnErrorCode() {
        responses.add(code("E1601"));
        responses.add("{\"statusCode\":\"S1000\",\"subscriptionStatus\":\"UNREGISTERED\"}");
        assertTrue(client.unsubscribe("8801712345678").unregistered());
        assertEquals(2, calls.get());

        calls.set(0);
        responses.clear();
        responses.add(code("E1313"));
        assertFalse(client.unsubscribe("8801712345678").unregistered());
        assertEquals(1, calls.get());
    }
}
