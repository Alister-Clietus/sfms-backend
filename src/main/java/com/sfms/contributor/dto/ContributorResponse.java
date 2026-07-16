package com.sfms.contributor.dto;


import com.sfms.contributor.entity.ContributorStatus;
import java.time.LocalDate;
import java.util.UUID;
import lombok.Builder;

@Builder
public record ContributorResponse(
        UUID id,
        UUID userId,
        String email,
        String displayName,
        LocalDate joinDate,
        ContributorStatus status
) {}