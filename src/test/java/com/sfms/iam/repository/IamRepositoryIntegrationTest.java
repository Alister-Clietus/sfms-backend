package com.sfms.iam.repository;


import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sfms.sfmsbackend.common.BasePostgresIntegrationTest;
import com.sfms.sfmsbackend.iam.entity.RoleCode;
import com.sfms.sfmsbackend.iam.entity.RoleStatus;
import com.sfms.sfmsbackend.iam.entity.User;
import com.sfms.sfmsbackend.iam.entity.UserRole;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.context.annotation.Import;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class IamRepositoryIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private UserRoleRepository userRoleRepository;

    private User savedUser;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();

        User user = User.builder()
                .email("test.constraint@sfms.local")
                .googleSubjectId("TEST-GOOGLE-ID-123")
                .displayName("Constraint Test User")
                .status(RoleStatus.ACTIVE)
                .build();

        savedUser = userRepository.saveAndFlush(user);
    }

    @Test
    void whenAssigningDuplicateRole_thenThrowDataIntegrityViolationException() {
        // 1. Assign first role (Success)
        UserRole firstRole = UserRole.builder()
                .user(savedUser)
                .name(RoleCode.REVIEWER)
                .assignedBy(savedUser) // self-assigned for test simplicity
                .build();
        userRoleRepository.saveAndFlush(firstRole);

        // 2. Attempt to assign the exact same role to the same user
        UserRole duplicateRole = UserRole.builder()
                .user(savedUser)
                .name(RoleCode.REVIEWER)
                .assignedBy(savedUser)
                .build();

        // 3. Verify Database uniquely constrained it (BR-040)
        assertThrows(DataIntegrityViolationException.class, () -> {
            userRoleRepository.saveAndFlush(duplicateRole);
        });
    }
}