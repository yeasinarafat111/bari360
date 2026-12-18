package com.southpawn.bari360.config;

import com.southpawn.bari360.applink.ApplinkClient;
import com.southpawn.bari360.applink.ApplinkClientImpl;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class AlertsConfig {
    @Bean("alertsApplinkClient")
    @ConditionalOnExpression("!'${bari360.alerts.app-id:}'.isEmpty()")
    ApplinkClient alertsApplinkClient(AppProperties main, AlertsProperties alerts) {
        return new ApplinkClientImpl(new AppProperties(alerts.appId(), alerts.password(), main.baseUrl()));
    }
}
