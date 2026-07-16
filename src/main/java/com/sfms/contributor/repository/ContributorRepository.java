package com.sfms.contributor.repository;


import com.sfms.contributor.entity.Contributor;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ContributorRepository extends JpaRepository<Contributor, UUID> {
    Optional<Contributor> findByUserId(UUID userId);
    boolean existsByUserId(UUID userId);
}
