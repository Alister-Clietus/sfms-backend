package com.sfms.payment.dto;


import java.math.BigDecimal;
import lombok.Builder;

@Builder
public record ObligationProgressResponse(
        BigDecimal totalObligation,
        BigDecimal totalVerified,
        BigDecimal totalPending,
        BigDecimal remainingBalance,
        boolean isFullyPaid,
        boolean hasOverpaid
) {}