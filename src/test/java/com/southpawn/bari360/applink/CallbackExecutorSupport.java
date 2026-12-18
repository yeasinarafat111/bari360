package com.southpawn.bari360.applink;

import static org.awaitility.Awaitility.await;

import java.time.Duration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/** Callbacks run after the HTTP answer, so a test waits until the callback executor has finished everything it was given. */
public final class CallbackExecutorSupport {
    private CallbackExecutorSupport() {}

    public static void drain(ThreadPoolTaskExecutor executor) {
        var pool = executor.getThreadPoolExecutor();
        await().atMost(Duration.ofSeconds(10)).until(() -> pool.getCompletedTaskCount() == pool.getTaskCount());
    }
}
