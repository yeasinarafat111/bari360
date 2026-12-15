package com.southpawn.bari360.config;

import com.southpawn.bari360.web.LandlordPlanGuard;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

@Configuration
public class WebConfig implements WebMvcConfigurer {

    private final LandlordPlanGuard planGuard;

    public WebConfig(LandlordPlanGuard planGuard) {
        this.planGuard = planGuard;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        // Landlord-only routes. /jobs is shared, so the guard lets non-landlords through.
        registry.addInterceptor(planGuard).addPathPatterns("/building", "/building/**", "/tenancy/requests", "/rent/**", "/jobs");
    }
}
