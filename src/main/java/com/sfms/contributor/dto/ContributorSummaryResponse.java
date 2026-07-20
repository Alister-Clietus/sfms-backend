package com.sfms.contributor.dto;


import com.sfms.payment.dto.ObligationProgressResponse;
import lombok.Builder;

@Builder
public record ContributorSummaryResponse(
        ContributorResponse profile,
        ObligationProgressResponse currentCycleProgress
) {}