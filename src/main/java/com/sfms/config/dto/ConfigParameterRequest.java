package com.sfms.config.dto;


import com.sfms.config.entity.ConfigParameterKey;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import java.math.BigDecimal;
import java.time.LocalDate;

public record ConfigParameterRequest(
        @NotNull(message = "Configuration key is required")
        ConfigParameterKey key,

        @NotNull(message = "Value is required")
        @DecimalMin(value = "0.00", message = "Configuration value cannot be negative")
        BigDecimal value,

        @NotNull(message = "Effective date is required")
        LocalDate effectiveFrom
) {}