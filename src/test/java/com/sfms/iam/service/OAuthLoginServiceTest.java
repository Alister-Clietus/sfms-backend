package com.sfms.iam.service;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.security.UserPrincipal;
import java.util.Collections;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

@ExtendWith(MockitoExtension.class)
class OAuthLoginServiceTest {

    @Mock
    private UserRepository userRepository;

    @Spy
    @InjectMocks
    private OAuthLoginService oauthLoginService;

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(oauthLoginService, "clientId", "test-client-id");
        ReflectionTestUtils.setField(oauthLoginService, "clientSecret", "test-client-secret");
        ReflectionTestUtils.setField(oauthLoginService, "redirectUri", "http://localhost/callback");
    }

    @Test
    void processGoogleCallback_NewUser_CreatesPendingRoleAssignment() throws Exception {
        String testEmail = "newuser@example.com";

        // Use Mockito to bypass the actual Google API HTTP call in the unit test
        // By spying on the service, we isolate the business logic (lookup/create).
        doReturn(testEmail).when(oauthLoginService).exchangeAndVerify(anyString(), anyString());

        when(userRepository.findByEmail(testEmail)).thenReturn(Optional.empty());

        User savedUser = User.builder()
                .id(UUID.randomUUID())
                .email(testEmail)
                .status(RoleStatus.PENDING_ROLE_ASSIGNMENT)
                .roles(Collections.emptySet())
                .build();

        when(userRepository.save(any(User.class))).thenReturn(savedUser);

        UserPrincipal principal = oauthLoginService.processGoogleCallback("auth-code", "code-verifier");

        assertNotNull(principal);
        assertEquals(testEmail, principal.getEmail());
        assertEquals(RoleStatus.PENDING_ROLE_ASSIGNMENT, principal.getStatus());
        verify(userRepository, times(1)).save(any(User.class));
    }

    @Test
    void processGoogleCallback_ExistingUser_LoadsCorrectly() throws Exception {
        String testEmail = "existing@example.com";

        doReturn(testEmail).when(oauthLoginService).exchangeAndVerify(anyString(), anyString());

        User existingUser = User.builder()
                .id(UUID.randomUUID())
                .email(testEmail)
                .status(RoleStatus.ACTIVE)
                .roles(Collections.emptySet())
                .build();

        when(userRepository.findByEmail(testEmail)).thenReturn(Optional.of(existingUser));

        UserPrincipal principal = oauthLoginService.processGoogleCallback("auth-code", "code-verifier");

        assertNotNull(principal);
        assertEquals(testEmail, principal.getEmail());
        assertEquals(RoleStatus.ACTIVE, principal.getStatus());
        verify(userRepository, never()).save(any(User.class));
    }
}