package com.southpawn.bari360.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/** Who users can contact (SUPPORT_PHONE, SUPPORT_EMAIL). Either may be blank; the support page shows what is set. */
@ConfigurationProperties(prefix = "bari360.support")
public record SupportProperties(String phone, String email) {

    public String phoneOrNull() {
        return phone == null || phone.isBlank() ? null : phone.trim();
    }

    public String emailOrNull() {
        return email == null || email.isBlank() ? null : email.trim();
    }
}
