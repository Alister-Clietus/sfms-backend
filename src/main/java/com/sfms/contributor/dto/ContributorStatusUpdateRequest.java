package com.sfms.contributor.dto;


import com.sfms.contributor.entity.ContributorStatus;
import jakarta.validation.constraints.NotNull;

public record ContributorStatusUpdateRequest(
        @NotNull(message = "New status is required")
        ContributorStatus status
) {}