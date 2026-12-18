package com.southpawn.bari360.config;

import java.util.concurrent.ThreadPoolExecutor;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableAsync;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * Applink callbacks are acknowledged first and processed here. The pool is small on purpose (the VM has under
 * 1 GB of RAM) and bounded: 2 to 4 threads and 200 waiting callbacks. If even that fills up, the request thread
 * does the work itself (slower acknowledgement, but nothing is dropped and nothing grows without limit).
 */
@Configuration
@EnableAsync
public class AsyncConfig {

    public static final String CALLBACK_EXECUTOR = "callbackExecutor";

    @Bean(CALLBACK_EXECUTOR)
    ThreadPoolTaskExecutor callbackExecutor() {
        var e = new ThreadPoolTaskExecutor();
        e.setThreadNamePrefix("callback-");
        e.setCorePoolSize(2);
        e.setMaxPoolSize(4);
        e.setQueueCapacity(200);
        e.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        e.setWaitForTasksToCompleteOnShutdown(true);
        e.setAwaitTerminationSeconds(20);
        return e;
    }
}
