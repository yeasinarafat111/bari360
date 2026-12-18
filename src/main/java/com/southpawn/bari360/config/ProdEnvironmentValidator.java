package com.southpawn.bari360.config;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.env.EnvironmentPostProcessor;
import org.springframework.core.Ordered;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.Profiles;

/**
 * In the prod profile, stops the app at startup with one clear message listing every missing setting,
 * instead of a "Could not resolve placeholder" for just the first one. Registered in META-INF/spring.factories.
 */
public class ProdEnvironmentValidator implements EnvironmentPostProcessor, Ordered {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment env, SpringApplication application) {
        if (!env.acceptsProfiles(Profiles.of("prod"))) return;
        var problems = RequiredSettings.problems(env::getProperty);
        if (!problems.isEmpty()) {
            throw new IllegalStateException("Bari360 cannot start in prod. Fix /etc/bari360/bari360.env: "
                    + String.join("; ", problems) + ".");
        }
    }

    @Override
    public int getOrder() {
        return Ordered.LOWEST_PRECEDENCE;
    }
}
