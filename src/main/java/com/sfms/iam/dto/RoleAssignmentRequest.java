package com.sfms.iam.dto;

import com.sfms.iam.entity.RoleCode;
import jakarta.validation.constraints.NotNull;

public record RoleAssignmentRequest(
        @NotNull(message = "Role code is required")
        RoleCode roleCode
) {}
