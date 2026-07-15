package com.sfms.config.dto;


import com.sfms.config.entity.ConfigParameterKey;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Builder;

@Builder
public record ConfigParameterResponse(
        UUID id,
        ConfigParameterKey parameterKey,
        BigDecimal value,
        LocalDate effectiveFrom,
        String setByEmail,
        Instant setAt
) {}
