package com.sfms.iam.service;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.repository.ContributorRepository;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.security.UserPrincipal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class OwnershipAuthorizationServiceTest {

    @Mock
    private ContributorRepository contributorRepository;

    @InjectMocks
    private OwnershipAuthorizationService authService;

    private UUID ownerUserId = UUID.randomUUID();
    private UUID strangerUserId = UUID.randomUUID();
    private UUID targetContributorId = UUID.randomUUID();
    private Contributor targetContributor;

    @BeforeEach
    void setUp() {
        User owner = User.builder().id(ownerUserId).build();
        targetContributor = Contributor.builder().id(targetContributorId).user(owner).build();
    }

    @Test
    void getContributor_OwnerAccess_Succeeds() {
        UserPrincipal ownerPrincipal = UserPrincipal.create(ownerUserId, "owner@example.com", RoleStatus.ACTIVE, List.of("CONTRIBUTOR"));
        when(contributorRepository.findById(targetContributorId)).thenReturn(Optional.of(targetContributor));

        Contributor result = authService.getContributorIfAuthorized(targetContributorId, ownerPrincipal);

        assertNotNull(result);
        assertEquals(ownerUserId, result.getUser().getId());
    }

    @Test
    void getContributor_AdminAccess_SucceedsDespiteNoOwnership() {
        UserPrincipal adminPrincipal = UserPrincipal.create(strangerUserId, "admin@example.com", RoleStatus.ACTIVE, List.of("ADMIN"));
        when(contributorRepository.findById(targetContributorId)).thenReturn(Optional.of(targetContributor));

        Contributor result = authService.getContributorIfAuthorized(targetContributorId, adminPrincipal);

        assertNotNull(result);
    }

    @Test
    void getContributor_StrangerAccess_Throws404Not403_ForAntiEnumeration() {
        // SEC-012 verification: The exception must be ResourceNotFoundException (mapped to 404),
        // not an AccessDeniedException (403), to prevent attackers from mapping active UUIDs.
        UserPrincipal strangerPrincipal = UserPrincipal.create(strangerUserId, "stranger@example.com", RoleStatus.ACTIVE, List.of("CONTRIBUTOR"));
        when(contributorRepository.findById(targetContributorId)).thenReturn(Optional.of(targetContributor));

        ResourceNotFoundException exception = assertThrows(ResourceNotFoundException.class, () -> {
            authService.getContributorIfAuthorized(targetContributorId, strangerPrincipal);
        });

        assertEquals("Contributor not found.", exception.getMessage());
    }
}