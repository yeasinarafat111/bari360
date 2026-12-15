package com.southpawn.bari360.auth;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Dev profile only: prints the sign-in code. This bean does not exist in any other profile. */
@Component
@Profile("dev")
class DevSignInCodeLog implements SignInCodeLog {
    private static final Logger log = LoggerFactory.getLogger(DevSignInCodeLog.class);

    @Override
    public void issued(String phone, String code) {
        log.info("DEV sign-in code for {}: {}", phone, code);
    }
}
