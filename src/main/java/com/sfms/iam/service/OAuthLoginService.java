package com.sfms.iam.service;


import com.google.api.client.googleapis.auth.oauth2.GoogleIdToken;
import com.google.api.client.googleapis.auth.oauth2.GoogleIdTokenVerifier;
import com.google.api.client.http.javanet.NetHttpTransport;
import com.google.api.client.json.gson.GsonFactory;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.security.UserPrincipal;
import java.util.Collections;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestClient;

@Service
@RequiredArgsConstructor
public class OAuthLoginService {

    private static final Logger log = LoggerFactory.getLogger(OAuthLoginService.class);
    private static final String GOOGLE_TOKEN_URL = "https://oauth2.googleapis.com/token";

    private final UserRepository userRepository;
    private final RestClient restClient = RestClient.create();

    @Value("${spring.security.oauth2.client.registration.google.client-id}")
    private String clientId;

    @Value("${spring.security.oauth2.client.registration.google.client-secret}")
    private String clientSecret;

    @Value("${spring.security.oauth2.client.registration.google.redirect-uri}")
    private String redirectUri;

    @Transactional
    public UserPrincipal processGoogleCallback(String code, String codeVerifier) {
        // 1. Exchange the Authorization Code + PKCE Verifier for Tokens (SEC-007)
        String idTokenString = exchangeCodeForIdToken(code, codeVerifier);

        // 2. Verify the Google ID Token Signature and Extract Identity
        GoogleIdToken.Payload payload = verifyIdToken(idTokenString);
        String email = payload.getEmail();

        if (email == null || !Boolean.TRUE.equals(payload.getEmailVerified())) {
            log.warn("OAuth login failed: Unverified or missing email from Google.");
            throw new UnauthorizedException("Email not verified by identity provider.");
        }

        // 3. Lookup or Create User (FR-IAM-002, BR-038)
        User user = userRepository.findByEmail(email).orElseGet(() -> createNewUser(email));

        // Map the database User entity to our Spring Security context principal
        List<String> roles = user.getRoles().stream()
                .map(role -> role.getName().name()) // Assuming Role entity has a 'name' enum property
                .toList();

        return UserPrincipal.create(user.getId(), user.getEmail(), user.getStatus(), roles);
    }

    private String exchangeCodeForIdToken(String code, String codeVerifier) {
        MultiValueMap<String, String> formData = new LinkedMultiValueMap<>();
        formData.add("client_id", clientId);
        formData.add("client_secret", clientSecret); // SEC-016: Pulled from env variables safely
        formData.add("code", code);
        formData.add("code_verifier", codeVerifier);
        formData.add("grant_type", "authorization_code");
        formData.add("redirect_uri", redirectUri);

        try {
            GoogleTokenResponse response = restClient.post()
                    .uri(GOOGLE_TOKEN_URL)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                    .body(formData)
                    .retrieve()
                    .body(GoogleTokenResponse.class);

            if (response == null || response.id_token() == null) {
                throw new UnauthorizedException("Failed to retrieve ID token from Google.");
            }
            return response.id_token();
        } catch (Exception e) {
            log.error("Error exchanging authorization code: {}", e.getMessage());
            throw new UnauthorizedException("Invalid authorization code or PKCE verifier.");
        }
    }

    private GoogleIdToken.Payload verifyIdToken(String idTokenString) {
        GoogleIdTokenVerifier verifier = new GoogleIdTokenVerifier.Builder(new NetHttpTransport(), new GsonFactory())
                .setAudience(Collections.singletonList(clientId))
                .build();

        try {
            GoogleIdToken idToken = verifier.verify(idTokenString);
            if (idToken != null) {
                return idToken.getPayload();
            } else {
                throw new UnauthorizedException("Invalid Google ID token signature.");
            }
        } catch (Exception e) {
            log.error("Google ID token verification failed", e);
            throw new UnauthorizedException("Failed to verify identity provider token.");
        }
    }

    private User createNewUser(String email) {
        log.info("Provisioning new user account for email: {}", email);
        User newUser = User.builder()
                .email(email)
                // BR-038: First login -> Pending Role Assignment
                .status(RoleStatus.PENDING_ROLE_ASSIGNMENT)
                .build();
        return userRepository.save(newUser);
    }

    // DTO for mapping Google's JSON response
    private record GoogleTokenResponse(String access_token, String id_token, Integer expires_in, String scope, String token_type) {}
}