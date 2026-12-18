package com.southpawn.bari360.applink;

import java.time.Duration;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;

/**
 * Retries a call only for transport errors (the caller says which) and transient Applink codes, with
 * exponential backoff, a little jitter, and a hard cap on attempts. Anything else is returned or thrown at once.
 * E1319 (daily limit) is transient in the spec but cannot clear within seconds, so it is not retried here.
 */
public final class RetryPolicy {

    public static final Set<String> TRANSIENT_CODES = Set.of("E1318", "E1341", "E1601", "E1602", "E1603");

    @FunctionalInterface
    public interface Sleeper {
        void sleep(Duration d);
    }

    private final int maxAttempts;
    private final Duration base;
    private final Duration cap;
    private final Sleeper sleeper;

    public RetryPolicy(int maxAttempts, Duration base, Duration cap, Sleeper sleeper) {
        this.maxAttempts = Math.max(1, maxAttempts);
        this.base = base;
        this.cap = cap;
        this.sleeper = sleeper;
    }

    /** 3 attempts, 300 ms then 600 ms (+ up to 25% jitter), never longer than 2 s. */
    public static RetryPolicy standard() {
        return new RetryPolicy(3, Duration.ofMillis(300), Duration.ofSeconds(2), d -> {
            try {
                Thread.sleep(d.toMillis());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        });
    }

    /** Exactly one attempt: for calls that must never be repeated (an OTP request). */
    public static RetryPolicy never() {
        return new RetryPolicy(1, Duration.ZERO, Duration.ZERO, d -> { });
    }

    public <T> T call(Supplier<T> attempt, Function<T, String> codeOf, Predicate<RuntimeException> retryableFailure) {
        for (int n = 1; ; n++) {
            try {
                T result = attempt.get();
                String code = result == null ? null : codeOf.apply(result);
                if (n >= maxAttempts || code == null || !TRANSIENT_CODES.contains(code)) return result;
            } catch (RuntimeException e) {
                if (n >= maxAttempts || !retryableFailure.test(e)) throw e;
            }
            sleeper.sleep(delayBefore(n + 1));
        }
    }

    Duration delayBefore(int attemptNumber) {
        long ms = Math.min(cap.toMillis(), base.toMillis() << Math.min(attemptNumber - 2, 20));
        long jitter = ms == 0 ? 0 : ThreadLocalRandom.current().nextLong(ms / 4 + 1);
        return Duration.ofMillis(Math.min(cap.toMillis(), ms + jitter));
    }
}
