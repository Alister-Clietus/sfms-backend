package com.sfms.iam.repository;


import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.UserRole;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRoleRepository extends JpaRepository<UserRole, UUID> {

    List<UserRole> findAllByUserId(UUID userId);

    // Programmatic check for BR-040 (preventing duplicate role assignment)
    boolean existsByUserIdAndName(UUID userId, RoleCode name);

    Optional<UserRole> findByUserIdAndName(UUID userId, RoleCode name);
}