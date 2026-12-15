package com.southpawn.bari360.applink.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;

/** One rule, one message: blank, letters and wrong length all get the same short hint. */
public record PlanOtpForm(
        @NotNull(message = "Enter the code from the SMS (4 to 8 digits)")
        @Pattern(regexp = "\\d{4,8}", message = "Enter the code from the SMS (4 to 8 digits)") String otp) {}
