package com.southpawn.bari360.tenancy;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record SearchForm(@NotBlank(message = "Enter a Bari Code, phone number or email") @Size(max = 100) String q) {}
