package com.southpawn.bari360.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "applink")
public record AppProperties(String appId, String password, String baseUrl) {}
