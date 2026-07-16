package com.sfms.contributor.service;


import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.service.ConfigurationService;
import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.repository.ContributionObligationRepository;
import com.sfms.payment.entity.PaymentCycle;
import java.math.BigDecimal;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class ObligationCalculatorService {

    private static final Logger log = LoggerFactory.getLogger(ObligationCalculatorService.class);

    private final ConfigurationService configurationService;
    private final ContributionObligationRepository obligationRepository;

    /**
     * Calculates and persists the financial obligation for a Contributor in a given cycle.
     * Enforces BR-001 by dynamically resolving the legally active rate based on the cycle's start date.
     * * @param contributor The active contributor profile.
     * @param cycle The resolved payment cycle.
     * @return The calculated (and saved) obligation record.
     */
    @Transactional
    public ContributionObligation calculateAndPersistObligation(Contributor contributor, PaymentCycle cycle) {
        log.debug("Calculating obligation for Contributor [{}] in Cycle [{}]", contributor.getId(), cycle.getCycleLabel());

        // 1. Check if an obligation already exists for this cycle (Idempotency)
        Optional<ContributionObligation> existingObligation = obligationRepository
                .findByContributorIdAndPaymentCycleId(contributor.getId(), cycle.getId());

        if (existingObligation.isPresent()) {
            log.debug("Obligation already exists for this cycle. Returning existing record.");
            return existingObligation.get();
        }

        // 2. Resolve the time-versioned Contribution Rate (BR-001)
        // We evaluate the rate active precisely on the *start date* of the payment cycle.
        BigDecimal activeRate = configurationService
                .getParameterValueAsOfDate(ConfigParameterKey.CONTRIBUTION_RATE, cycle.getStartDate())
                .orElseThrow(() -> new IllegalStateException(
                        "Cannot calculate obligation: No active CONTRIBUTION_RATE found for cycle start date " + cycle.getStartDate()));

        // 3. Persist the Obligation
        ContributionObligation newObligation = ContributionObligation.builder()
                .contributor(contributor)
                .paymentCycle(cycle)
                .amount(activeRate)
                .build();

        ContributionObligation savedObligation = obligationRepository.save(newObligation);

        log.info("Generated new obligation of {} for Contributor [{}] in Cycle [{}]",
                activeRate, contributor.getId(), cycle.getCycleLabel());

        return savedObligation;
    }
}