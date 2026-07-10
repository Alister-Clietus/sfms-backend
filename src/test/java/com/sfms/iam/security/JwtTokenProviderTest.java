package com.sfms.iam.security;


import static org.junit.jupiter.api.Assertions.*;

import com.sfms.sfmsbackend.iam.entity.RoleStatus;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

class JwtTokenProviderTest {

    private JwtTokenProvider jwtTokenProvider;
    private UserPrincipal mockUser;

    // 512-bit secure secret for testing
    private final String testSecret = "0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF0123456789ABCDEF";

    @BeforeEach
    void setUp() {
        jwtTokenProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtSecret", testSecret);
        ReflectionTestUtils.setField(jwtTokenProvider, "jwtExpirationInMs", 3600000L); // 1 hour
        jwtTokenProvider.init();

        mockUser = UserPrincipal.create(
                UUID.randomUUID(),
                "test@example.com",
                RoleStatus.ACTIVE,
                List.of("ADMIN", "USER")
        );
    }

    @Test
    void testGenerateAndValidateToken_Success() {
        String token = jwtTokenProvider.generateToken(mockUser);

        assertNotNull(token);
        assertTrue(jwtTokenProvider.validateToken(token));
        assertEquals(mockUser.getId(), jwtTokenProvider.getUserIdFromJWT(token));
        assertEquals(RoleStatus.ACTIVE.name(), jwtTokenProvider.getStatusFromJWT(token));

        List<String> roles = jwtTokenProvider.getRolesFromJWT(token);
        assertTrue(roles.contains("ROLE_ADMIN"));
        assertTrue(roles.contains("ROLE_USER"));
    }

    @Test
    void testValidateToken_Expired() {
        // Create a token provider with 0ms expiration
        JwtTokenProvider expiredProvider = new JwtTokenProvider();
        ReflectionTestUtils.setField(expiredProvider, "jwtSecret", testSecret);
        ReflectionTestUtils.setField(expiredProvider, "jwtExpirationInMs", -1000L); // Expired 1 second ago
        expiredProvider.init();

        String expiredToken = expiredProvider.generateToken(mockUser);

        assertFalse(jwtTokenProvider.validateToken(expiredToken));
    }

    @Test
    void testValidateToken_InvalidSignature() {
        String validToken = jwtTokenProvider.generateToken(mockUser);

        // Tamper with the token by appending characters
        String tamperedToken = validToken + "tampered";

        assertFalse(jwtTokenProvider.validateToken(tamperedToken));
    }
}