package com.sfms.iam.service;


import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.repository.ContributorRepository;
import com.sfms.iam.security.UserPrincipal;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class OwnershipAuthorizationService {

    private static final Logger log = LoggerFactory.getLogger(OwnershipAuthorizationService.class);

    private final ContributorRepository contributorRepository;

    /**
     * Retrieves a Contributor profile securely.
     * Enforces Object-Level Authorization (SEC-011) and Anti-Enumeration (SEC-012).
     * * @param contributorId The ID of the requested profile.
     * @param currentUser The currently authenticated user making the request.
     * @return The Contributor entity if authorized.
     * @throws ResourceNotFoundException if the record doesn't exist OR if the user doesn't own it (and isn't an Admin).
     */
    @Transactional(readOnly = true)
    public Contributor getContributorIfAuthorized(UUID contributorId, UserPrincipal currentUser) {

        boolean isAdmin = currentUser.getAuthorities().stream()
                .anyMatch(auth -> auth.getAuthority().equals("ROLE_ADMIN"));

        Contributor contributor = contributorRepository.findById(contributorId)
                .orElseThrow(() -> {
                    log.debug("Contributor ID {} genuinely not found in database.", contributorId);
                    return new ResourceNotFoundException("Contributor not found.");
                });

        // 1. Admin Override (Dual-authorization pattern)
        if (isAdmin) {
            return contributor;
        }

        // 2. Exact Ownership Check
        if (contributor.getUser().getId().equals(currentUser.getId())) {
            return contributor;
        }

        // 3. SEC-012: Object-level denial.
        // We throw a 404 instead of a 403 to prevent the attacker from knowing this UUID exists.
        log.warn("Security Event: User {} attempted unauthorized access to Contributor ID {}",
                currentUser.getId(), contributorId);

        throw new ResourceNotFoundException("Contributor not found.");
    }

    /**
     * Convenience method to fetch the currently authenticated user's own profile directly.
     */
    @Transactional(readOnly = true)
    public Contributor getOwnContributorProfile(UUID userId) {
        return contributorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Your Contributor profile does not exist."));
    }
}
