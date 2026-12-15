package com.southpawn.bari360.auth;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

/** Every profile except dev: sign-in codes are never logged. */
@Component
@Profile("!dev")
class NoopSignInCodeLog implements SignInCodeLog {
    @Override
    public void issued(String phone, String code) {
        // intentionally empty
    }
}
