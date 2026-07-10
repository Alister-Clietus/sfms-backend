package com.sfms.iam.controller;


import com.sfms.common.response.ApiResponse;
import com.sfms.iam.dto.UserProfileResponse;
import com.sfms.iam.security.UserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.stream.Collectors;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/users")
@Tag(name = "Users", description = "Endpoints for user profile and management")
public class UserController {

    @Operation(summary = "Get current authenticated user profile", security = @SecurityRequirement(name = "cookieAuth"))
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<UserProfileResponse>> getCurrentUser(
            @AuthenticationPrincipal UserPrincipal currentUser) {

        List<String> roles = currentUser.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(role -> role.replace("ROLE_", ""))
                .collect(Collectors.toList());

        UserProfileResponse profileResponse = UserProfileResponse.builder()
                .id(currentUser.getId())
                .email(currentUser.getEmail())
                .status(currentUser.getStatus())
                .roles(roles)
                .build();

        return ResponseEntity.ok(ApiResponse.success(profileResponse, "User profile retrieved successfully"));
    }
}