package com.sfms.iam.controller;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfms.sfmsbackend.iam.dto.OAuthCallbackRequest;
import com.sfms.sfmsbackend.iam.entity.RoleStatus;
import com.sfms.sfmsbackend.iam.security.UserPrincipal;
import com.sfms.sfmsbackend.iam.service.OAuthLoginService;
import com.sfms.sfmsbackend.iam.util.CookieUtils;
import jakarta.servlet.http.Cookie;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
@Testcontainers
class AuthIntegrationTest {

    @Container
    static PostgreSQLContainer<?> postgres = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("sfms_test_db")
            .withUsername("test_user")
            .withPassword("test_pass");

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", postgres::getJdbcUrl);
        registry.add("spring.datasource.username", postgres::getUsername);
        registry.add("spring.datasource.password", postgres::getPassword);
        registry.add("spring.flyway.enabled", () -> "true");
    }

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    @MockBean
    private OAuthLoginService oauthLoginService;

    @Test
    void testUnauthorizedAccess_Returns401() throws Exception {
        // SEC-005: Fail-closed verification
        mockMvc.perform(get("/api/v1/users/me"))
                .andExpect(status().isForbidden()); // Spring Security throws 403/401 when no context is present
    }

    @Test
    void testOAuthCallback_CreatesSession_And_LogoutInvalidatesIt() throws Exception {
        // 1. Mock the OAuth Service to simulate successful Google Auth
        UserPrincipal mockPrincipal = UserPrincipal.create(
                UUID.randomUUID(),
                "integration@example.com",
                RoleStatus.PENDING_ROLE_ASSIGNMENT,
                List.of()
        );
        when(oauthLoginService.processGoogleCallback(anyString(), anyString())).thenReturn(mockPrincipal);

        OAuthCallbackRequest request = new OAuthCallbackRequest("auth-code", "pkce-verifier");

        // 2. Perform Login
        MvcResult loginResult = mockMvc.perform(post("/api/v1/auth/oauth/callback")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isOk())
                .andExpect(cookie().exists(CookieUtils.SESSION_COOKIE_NAME))
                .andExpect(cookie().httpOnly(CookieUtils.SESSION_COOKIE_NAME, true))
                .andExpect(jsonPath("$.data.email").value("integration@example.com"))
                .andExpect(jsonPath("$.data.status").value("PENDING_ROLE_ASSIGNMENT"))
                .andReturn();

        Cookie sessionCookie = loginResult.getResponse().getCookie(CookieUtils.SESSION_COOKIE_NAME);
        assertNotNull(sessionCookie);

        // 3. Access Protected Endpoint with valid cookie
        mockMvc.perform(get("/api/v1/users/me").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.email").value("integration@example.com"));

        // 4. Perform Logout (AUTHZ-007)
        mockMvc.perform(post("/api/v1/auth/logout").cookie(sessionCookie))
                .andExpect(status().isOk())
                .andExpect(cookie().maxAge(CookieUtils.SESSION_COOKIE_NAME, 0)); // Cookie cleared on client

        // 5. Attempt reuse of the blocked JWT server-side
        mockMvc.perform(get("/api/v1/users/me").cookie(sessionCookie))
                .andExpect(status().isForbidden()); // Blocklist prevents authentication
    }
}
