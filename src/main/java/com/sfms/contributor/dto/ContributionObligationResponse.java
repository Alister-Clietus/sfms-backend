package com.sfms.contributor.dto;


import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record ContributionObligationResponse(
        UUID id,
        UUID paymentCycleId,
        String cycleLabel,
        BigDecimal amount,
        Instant generatedAt
) {}
