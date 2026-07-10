package com.sfms.iam.dto;


import java.util.List;
import java.util.UUID;

import com.sfms.iam.entity.RoleStatus;
import lombok.Builder;

@Builder
public record UserProfileResponse(
        UUID id,
        String email,
        RoleStatus status,
        List<String> roles
) {}