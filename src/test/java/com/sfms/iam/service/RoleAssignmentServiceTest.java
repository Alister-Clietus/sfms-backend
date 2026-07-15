package com.sfms.iam.service;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.RoleAlreadyAssignedException;
import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.entity.UserRole;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.repository.UserRoleRepository;
import com.sfms.iam.service.impl.IamServiceImpl;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class RoleAssignmentServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private UserRoleRepository userRoleRepository;

    @Mock
    private AuditLogStubService auditLogStubService;

    @InjectMocks
    private IamServiceImpl iamService;

    private User targetUser;
    private User adminUser;

    @BeforeEach
    void setUp() {
        targetUser = User.builder()
                .id(UUID.randomUUID())
                .status(RoleStatus.PENDING_ROLE_ASSIGNMENT)
                .build();

        adminUser = User.builder()
                .id(UUID.randomUUID())
                .status(RoleStatus.ACTIVE)
                .build();
    }

    @Test
    void assignRole_DuplicateAssignmentRejected() {
        when(userRoleRepository.existsByUserIdAndName(targetUser.getId(), RoleCode.CONTRIBUTOR)).thenReturn(true);

        assertThrows(RoleAlreadyAssignedException.class, () -> {
            iamService.assignRole(targetUser.getId(), RoleCode.CONTRIBUTOR, adminUser.getId());
        });

        verify(userRoleRepository, never()).save(any(UserRole.class));
    }

    @Test
    void assignRole_SuccessfulAssignment_ActivatesUserAndLogsAudit() {
        when(userRoleRepository.existsByUserIdAndName(targetUser.getId(), RoleCode.CONTRIBUTOR)).thenReturn(false);
        when(userRepository.findById(targetUser.getId())).thenReturn(Optional.of(targetUser));
        when(userRepository.findById(adminUser.getId())).thenReturn(Optional.of(adminUser));

        UserRole mockSavedRole = UserRole.builder().id(UUID.randomUUID()).build();
        when(userRoleRepository.save(any(UserRole.class))).thenReturn(mockSavedRole);

        iamService.assignRole(targetUser.getId(), RoleCode.CONTRIBUTOR, adminUser.getId());

        // Verify BR-040 Activation
        assertEquals(RoleStatus.ACTIVE, targetUser.getStatus());
        verify(userRepository).save(targetUser);

        // Verify Audit write-through
        verify(auditLogStubService).logEvent(eq("ASSIGN_ROLE"), eq("UserRole"), anyString(), anyMap(), eq(adminUser));
    }
}