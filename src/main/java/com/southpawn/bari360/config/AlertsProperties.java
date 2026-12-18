package com.southpawn.bari360.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** The optional second Applink app for free alerts. Empty app id = disabled (the default). */
@ConfigurationProperties(prefix = "bari360.alerts")
public record AlertsProperties(String appId, String password) {
    public boolean enabled() {
        return appId != null && !appId.isBlank() && password != null && !password.isBlank();
    }
}
