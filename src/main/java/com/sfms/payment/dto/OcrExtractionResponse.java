package com.sfms.payment.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.Builder;

@Builder
public record OcrExtractionResponse(
        BigDecimal suggestedAmount,
        LocalDate suggestedDate,
        String suggestedTransactionId,
        boolean extractionSuccessful,
        String message
) {}
