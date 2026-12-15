package com.southpawn.bari360.tenancy;

import jakarta.validation.constraints.NotNull;

public record RequestForm(@NotNull(message = "Choose a flat") Long flatId) {}
