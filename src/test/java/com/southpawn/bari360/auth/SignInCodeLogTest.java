package com.southpawn.bari360.auth;

import static org.junit.jupiter.api.Assertions.*;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class SignInCodeLogTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(DevSignInCodeLog.class, NoopSignInCodeLog.class);

    @Test
    void devProfileLogsTheCode() {
        var logger = (Logger) LoggerFactory.getLogger(DevSignInCodeLog.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            runner.withInitializer(c -> c.getEnvironment().setActiveProfiles("dev")).run(ctx -> {
                assertInstanceOf(DevSignInCodeLog.class, ctx.getBean(SignInCodeLog.class));
                ctx.getBean(SignInCodeLog.class).issued("8801712345678", "123456");
            });
        } finally {
            logger.detachAppender(appender);
        }
        assertEquals(1, appender.list.size());
        assertEquals("DEV sign-in code for 8801712345678: 123456", appender.list.get(0).getFormattedMessage());
    }

    @Test
    void otherProfilesNeverLogTheCode() {
        var logger = (Logger) LoggerFactory.getLogger(DevSignInCodeLog.class);
        var appender = new ListAppender<ILoggingEvent>();
        appender.start();
        logger.addAppender(appender);
        try {
            runner.withInitializer(c -> c.getEnvironment().setActiveProfiles("prod")).run(ctx -> {
                assertInstanceOf(NoopSignInCodeLog.class, ctx.getBean(SignInCodeLog.class));
                ctx.getBean(SignInCodeLog.class).issued("8801712345678", "123456");
            });
        } finally {
            logger.detachAppender(appender);
        }
        assertTrue(appender.list.isEmpty());
    }
}
