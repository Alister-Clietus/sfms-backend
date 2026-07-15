package com.sfms.iam.controller;


import com.sfms.common.response.ApiResponse;
import com.sfms.iam.dto.RoleAssignmentRequest;
import com.sfms.iam.dto.UserResponse;
import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.User;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.iam.service.impl.IamServiceImpl;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@RequiredArgsConstructor
@Tag(name = "User Role Management", description = "Admin endpoints for user onboarding and role assignment")
@SecurityRequirement(name = "cookieAuth")
public class UserRoleController {

    private final IamServiceImpl iamService;

    @Operation(summary = "Get list of users pending role assignment")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping("/pending")
    public ResponseEntity<ApiResponse<List<UserResponse>>> getPendingUsers() {
        List<UserResponse> pendingUsers = iamService.getPendingUsers().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(pendingUsers, "Pending users retrieved successfully"));
    }

    @Operation(summary = "Assign a role to a user")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping("/{userId}/roles")
    public ResponseEntity<ApiResponse<Void>> assignRole(
            @PathVariable UUID userId,
            @Valid @RequestBody RoleAssignmentRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        iamService.assignRole(userId, request.roleCode(), currentUser.getId());

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(null, "Role assigned successfully"));
    }

    @Operation(summary = "Revoke a role from a user")
    @PreAuthorize("hasRole('ADMIN')")
    @DeleteMapping("/{userId}/roles/{roleCode}")
    public ResponseEntity<ApiResponse<Void>> revokeRole(
            @PathVariable UUID userId,
            @PathVariable RoleCode roleCode,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        iamService.revokeRole(userId, roleCode, currentUser.getId());

        return ResponseEntity.ok(ApiResponse.success(null, "Role revoked successfully"));
    }

    private UserResponse mapToResponse(User user) {
        return UserResponse.builder()
                .id(user.getId())
                .email(user.getEmail())
                .displayName(user.getDisplayName())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .build();
    }
}