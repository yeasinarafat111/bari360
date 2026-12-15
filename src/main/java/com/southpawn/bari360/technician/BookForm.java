package com.southpawn.bari360.technician;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BookForm(
        @NotBlank(message = "Tell the technician what needs fixing")
        @Size(min = 5, max = 1000, message = "Use between 5 and 1000 characters") String description) {}
