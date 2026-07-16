package com.sfms.contributor.repository;


import com.sfms.contributor.entity.ContributionObligation;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface ContributionObligationRepository extends JpaRepository<ContributionObligation, UUID> {
    List<ContributionObligation> findAllByContributorIdOrderByGeneratedAtDesc(UUID contributorId);
    Optional<ContributionObligation> findByContributorIdAndPaymentCycleId(UUID contributorId, UUID paymentCycleId);
}