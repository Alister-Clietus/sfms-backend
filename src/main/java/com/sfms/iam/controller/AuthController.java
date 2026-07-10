package com.sfms.iam.controller;


import com.sfms.common.response.ApiResponse;
import com.sfms.sfmsbackend.iam.dto.OAuthCallbackRequest;
import com.sfms.sfmsbackend.iam.dto.UserProfileResponse;
import com.sfms.sfmsbackend.iam.security.JwtTokenProvider;
import com.sfms.sfmsbackend.iam.security.UserPrincipal;
import com.sfms.sfmsbackend.iam.service.OAuthLoginService;
import com.sfms.sfmsbackend.iam.service.TokenBlocklistService;
import com.sfms.sfmsbackend.iam.util.CookieUtils;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.List;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.util.WebUtils;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
@Tag(name = "Authentication", description = "Endpoints for OAuth login, logout, and session management")
public class AuthController {

    private final OAuthLoginService oauthLoginService;
    private final JwtTokenProvider jwtTokenProvider;
    private final CookieUtils cookieUtils;
    private final TokenBlocklistService tokenBlocklistService;

    @Operation(summary = "Exchange Google OAuth code for application session")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Successfully authenticated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "401", description = "Invalid authorization code or signature", content = @Content(schema = @Schema(hidden = true)))
    })
    @PostMapping("/oauth/callback")
    public ResponseEntity<ApiResponse<UserProfileResponse>> authenticateViaGoogle(
            @Valid @RequestBody OAuthCallbackRequest request,
            HttpServletResponse response) {

        // 1. Process Google Code & Retrieve Identity (FR-IAM-002, BR-038)
        UserPrincipal userPrincipal = oauthLoginService.processGoogleCallback(request.code(), request.codeVerifier());

        // 2. Generate Application JWT (AUTHN-001)
        String jwt = jwtTokenProvider.generateToken(userPrincipal);

        // 3. Set HttpOnly Cookie (AUTHN-003)
        cookieUtils.addSessionCookie(response, jwt);

        // 4. Construct Response Data
        List<String> roles = userPrincipal.getAuthorities().stream()
                .map(GrantedAuthority::getAuthority)
                .map(role -> role.replace("ROLE_", ""))
                .collect(Collectors.toList());

        UserProfileResponse profileResponse = UserProfileResponse.builder()
                .id(userPrincipal.getId())
                .email(userPrincipal.getEmail())
                .status(userPrincipal.getStatus())
                .roles(roles)
                .build();

        return ResponseEntity.ok(ApiResponse.success(profileResponse, "Authentication successful"));
    }

    @Operation(summary = "Invalidate the current session (Logout)")
    @PostMapping("/logout")
    public ResponseEntity<ApiResponse<Void>> logout(HttpServletRequest request, HttpServletResponse response) {
        var cookie = WebUtils.getCookie(request, CookieUtils.SESSION_COOKIE_NAME);

        if (cookie != null && cookie.getValue() != null && !cookie.getValue().isBlank()) {
            String token = cookie.getValue();
            if (jwtTokenProvider.validateToken(token)) {
                // Add the valid token to the blocklist to prevent reuse (AUTHZ-007)
                String jti = jwtTokenProvider.getJtiFromJWT(token);
                var expiresAt = jwtTokenProvider.getExpirationFromJWT(token).toInstant();
                tokenBlocklistService.blockToken(jti, expiresAt);
            }
        }

        // Clear the cookie from the client's browser
        cookieUtils.clearSessionCookie(response);

        return ResponseEntity.ok(ApiResponse.success(null, "Successfully logged out"));
    }
}
