package com.sfms.payment.dto;


import com.sfms.payment.entity.Payment;
import lombok.Builder;

@Builder
public record PaymentSubmissionResult(
        Payment payment,
        boolean exceedsRemaining
) {}
