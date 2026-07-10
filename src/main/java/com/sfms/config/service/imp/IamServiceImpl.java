package com.sfms.config.service.imp;


import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.User;
import com.sfms.iam.entity.UserRole;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.repository.UserRoleRepository;
import com.sfms.iam.service.IamService;
import java.util.List;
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

    @Override
    @Transactional
    public User provisionNewUser(String email, String googleSubjectId, String displayName) {
        // TODO (Day 4): Implement user provisioning logic (BR-038)
        return null;
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<User> getUserByEmail(String email) {
        // TODO (Day 4): Implement lookup
        return Optional.empty();
    }

    @Override
    @Transactional
    public UserRole assignRole(UUID targetUserId, RoleCode roleCode, UUID assignedByUserId) {
        // TODO (Day 4): Implement role assignment with BR-040 enforcement
        return null;
    }

    @Override
    @Transactional
    public void revokeRole(UUID targetUserId, RoleCode roleCode) {
        // TODO (Day 4): Implement role revocation logic
    }

    @Override
    @Transactional(readOnly = true)
    public List<UserRole> getUserRoles(UUID userId) {
        // TODO (Day 4): Implement role retrieval
        return List.of();
    }
}