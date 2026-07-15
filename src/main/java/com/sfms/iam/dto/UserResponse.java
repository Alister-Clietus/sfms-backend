package com.sfms.iam.dto;


import com.sfms.iam.entity.RoleStatus;
import java.time.Instant;
import java.util.UUID;
import lombok.Builder;

@Builder
public record UserResponse(
        UUID id,
        String email,
        String displayName,
        RoleStatus status,
        Instant createdAt
) {}