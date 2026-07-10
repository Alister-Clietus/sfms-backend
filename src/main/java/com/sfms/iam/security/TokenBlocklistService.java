package com.sfms.iam.security;



import java.time.Instant;

import com.sfms.iam.entity.TokenBlocklist;
import com.sfms.iam.repository.TokenBlocklistRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TokenBlocklistService {

    private static final Logger log = LoggerFactory.getLogger(TokenBlocklistService.class);
    private final TokenBlocklistRepository tokenBlocklistRepository;

    @Transactional
    public void blockToken(String jti, Instant expiresAt) {
        if (jti != null && expiresAt != null) {
            TokenBlocklist blocklistEntry = TokenBlocklist.builder()
                    .jti(jti)
                    .expiresAt(expiresAt)
                    .build();
            tokenBlocklistRepository.save(blocklistEntry);
            log.debug("Token with jti {} added to blocklist", jti);
        }
    }

    @Transactional(readOnly = true)
    public boolean isTokenBlocked(String jti) {
        return tokenBlocklistRepository.existsById(jti);
    }

    /**
     * Scheduled task to clean up expired tokens from the blocklist.
     * Runs every hour to prevent the table from growing indefinitely.
     */
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void cleanUpExpiredTokens() {
        log.info("Running scheduled cleanup for expired blocklist tokens");
        tokenBlocklistRepository.deleteExpiredTokens(Instant.now());
    }
}