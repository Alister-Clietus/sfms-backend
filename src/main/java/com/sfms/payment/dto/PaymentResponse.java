package com.sfms.payment.dto;


import com.sfms.payment.entity.PaymentStatus;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Builder;

@Builder
public record PaymentResponse(
        UUID id,
        BigDecimal amount,
        LocalDate transactionDate,
        String transactionId,
        String cycleLabel,
        PaymentStatus status,
        UUID screenshotDocumentId,
        Instant createdAt,

        // Added for Day 8: UC-01 A2 (Overpayment Flag)
        boolean exceedsRemaining
) {}
