package com.sfms.iam.service;

import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class TokenBlocklistService {

    // jti -> expiry instant. Once a token's natural expiry passes,
    // it's harmless to keep around (it would be rejected anyway) but
    // we clean up periodically to avoid unbounded memory growth.
    private final Map<String, Instant> blockedJtis = new ConcurrentHashMap<>();

    public void blockToken(String jti, Instant expiresAt) {
        blockedJtis.put(jti, expiresAt);
        cleanupExpired();
    }

    public boolean isBlocked(String jti) {
        return blockedJtis.containsKey(jti);
    }

    private void cleanupExpired() {
        Instant now = Instant.now();
        blockedJtis.entrySet().removeIf(entry -> entry.getValue().isBefore(now));
    }
}