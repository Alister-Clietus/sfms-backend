package com.sfms.iam.service.impl;


import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.common.exception.RoleAlreadyAssignedException;
import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.entity.UserRole;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.repository.UserRoleRepository;
import com.sfms.iam.service.IamService;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class IamServiceImpl implements IamService {

    private static final Logger log = LoggerFactory.getLogger(IamServiceImpl.class);

    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final AuditLogStubService auditLogStubService;

    @Override
    @Transactional
    public User provisionNewUser(String email, String googleSubjectId, String displayName) {
        log.info("Provisioning new user account for email: {}", email);
        User newUser = User.builder()
                .email(email)
                .googleSubjectId(googleSubjectId)
                .displayName(displayName)
                .status(RoleStatus.PENDING_ROLE_ASSIGNMENT)
                .build();
        return userRepository.save(newUser);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> getUserByEmail(String email) {
        return userRepository.findByEmail(email);
    }

    @Override
    @Transactional(readOnly = true)
    public List<User> getPendingUsers() {
        return userRepository.findAllByStatusOrderByCreatedAtAsc(RoleStatus.PENDING_ROLE_ASSIGNMENT);
    }

    @Override
    @Transactional
    public UserRole assignRole(UUID targetUserId, RoleCode roleCode, UUID assignedByUserId) {
        log.info("Attempting to assign role {} to user {}", roleCode, targetUserId);

        // BR-040, VAL-CROSS-004: Check for duplicate active assignment
        if (userRoleRepository.existsByUserIdAndName(targetUserId, roleCode)) {
            throw new RoleAlreadyAssignedException("User already possesses the requested role.");
        }

        User targetUser = userRepository.findById(targetUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Target user not found"));

        User assigningAdmin = userRepository.findById(assignedByUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Assigning admin not found"));

        UserRole userRole = UserRole.builder()
                .user(targetUser)
                .name(roleCode)
                .assignedBy(assigningAdmin)
                .build();

        UserRole savedRole = userRoleRepository.save(userRole);

        // FR-IAM-002: If user is pending, assignment of first role activates their account
        if (targetUser.getStatus() == RoleStatus.PENDING_ROLE_ASSIGNMENT) {
            targetUser.setStatus(RoleStatus.ACTIVE);
            userRepository.save(targetUser);
            log.info("User {} status updated to ACTIVE upon first role assignment", targetUserId);
        }

        // AUDIT-IMPL-001 (Early Stub): Record the role assignment
        auditLogStubService.logEvent("ASSIGN_ROLE", "UserRole", savedRole.getId().toString(),
                Map.of("user_id", targetUserId.toString(), "role", roleCode.name()), assigningAdmin);

        return savedRole;
    }

    @Override
    @Transactional
    public void revokeRole(UUID targetUserId, RoleCode roleCode, UUID revokedByUserId) {
        log.info("Attempting to revoke role {} from user {}", roleCode, targetUserId);

        UserRole roleToRevoke = userRoleRepository.findByUserIdAndName(targetUserId, roleCode)
                .orElseThrow(() -> new ResourceNotFoundException("Role assignment not found for this user"));

        User revokingAdmin = userRepository.findById(revokedByUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Revoking admin not found"));

        userRoleRepository.delete(roleToRevoke);

        // AUDIT-IMPL-001 (Early Stub): Record the role revocation
        auditLogStubService.logEvent("REVOKE_ROLE", "UserRole", roleToRevoke.getId().toString(),
                Map.of("user_id", targetUserId.toString(), "role", roleCode.name()), revokingAdmin);

        // If the user has no more roles, suspend them (business rule implementation)
        if (userRoleRepository.findAllByUserId(targetUserId).isEmpty()) {
            User targetUser = roleToRevoke.getUser();
            targetUser.setStatus(RoleStatus.SUSPENDED);
            userRepository.save(targetUser);
            log.info("User {} suspended due to zero active roles", targetUserId);
        }
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserRole> getUserRoles(UUID userId) {
        return userRoleRepository.findAllByUserId(userId);
    }
}