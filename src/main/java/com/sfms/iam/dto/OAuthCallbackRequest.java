package com.sfms.iam.dto;

import jakarta.validation.constraints.NotBlank;

public record OAuthCallbackRequest(
        @NotBlank(message = "Authorization code is required")
        String code,

        @NotBlank(message = "PKCE code verifier is required")
        String codeVerifier
) {}