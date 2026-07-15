package com.sfms.iam.repository;


import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByEmail(String email);

    Optional<User> findByGoogleSubjectId(String googleSubjectId);

    boolean existsByEmail(String email);

    List<User> findAllByStatusOrderByCreatedAtAsc(RoleStatus status);
}