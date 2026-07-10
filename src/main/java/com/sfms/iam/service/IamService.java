package com.sfms.iam.service;

import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.User;
import com.sfms.iam.entity.UserRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface IamService {

    /**
     * Provisions a new user account upon first login.
     */
    User provisionNewUser(String email, String googleSubjectId, String displayName);

    /**
     * Retrieves a user by their email address.
     */
    Optional<User> getUserByEmail(String email);

    /**
     * Assigns a role to a user. Enforces BR-040 (duplicate role prevention).
     */
    UserRole assignRole(UUID targetUserId, RoleCode roleCode, UUID assignedByUserId);

    /**
     * Revokes an active role from a user.
     */
    void revokeRole(UUID targetUserId, RoleCode roleCode);

    /**
     * Retrieves all active roles for a specific user.
     */
    List<UserRole> getUserRoles(UUID userId);
}
