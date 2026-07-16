package com.sfms.payment.service;


import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.ConfigurationResolutionException;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.service.ConfigurationService;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.repository.PaymentCycleRepository;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.Month;
import java.util.Map;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PaymentCycleResolver {

    private static final Logger log = LoggerFactory.getLogger(PaymentCycleResolver.class);

    private final PaymentCycleRepository paymentCycleRepository;
    private final ConfigurationService configurationService;
    private final AuditLogStubService auditLogStubService;

    /**
     * Resolves the PaymentCycle containing the target date.
     * If it does not exist, it auto-generates the cycle based on the system configuration.
     * Uses SERIALIZABLE isolation to prevent race conditions when creating new cycle boundaries concurrently.
     *
     * @param targetDate The date to resolve into a cycle.
     * @return The active PaymentCycle for that date.
     */
    @Transactional(isolation = Isolation.SERIALIZABLE)
    public PaymentCycle resolveCycleForDate(LocalDate targetDate) {
        log.debug("Resolving payment cycle for date: {}", targetDate);

        Optional<PaymentCycle> existingCycle = paymentCycleRepository.findCycleContainingDate(targetDate);

        if (existingCycle.isPresent()) {
            return existingCycle.get();
        }

        log.info("No existing payment cycle found containing date {}. Auto-provisioning...", targetDate);
        return provisionNewCycle(targetDate);
    }

    private PaymentCycle provisionNewCycle(LocalDate targetDate) {
        // 1. Retrieve the configured cycle start boundary (e.g., 10.01 for Oct 1st)
        BigDecimal boundaryConfig = configurationService
                .getParameterValueAsOfDate(ConfigParameterKey.CYCLE_START_MONTH_DAY, targetDate)
                .orElseThrow(() -> new ConfigurationResolutionException(
                        "Cannot resolve payment cycle: CYCLE_START_MONTH_DAY configuration is missing for " + targetDate));

        // 2. Parse the MM.DD format from the BigDecimal securely
        int startMonth = boundaryConfig.intValue();
        int startDay = boundaryConfig.remainder(BigDecimal.ONE)
                .multiply(new BigDecimal("100"))
                .setScale(0, RoundingMode.HALF_UP)
                .intValue();

        if (startMonth < 1 || startMonth > 12 || startDay < 1 || startDay > 31) {
            throw new IllegalStateException("Invalid CYCLE_START_MONTH_DAY configuration value: " + boundaryConfig);
        }

        // 3. Calculate cycle boundaries
        LocalDate cycleStart;
        LocalDate cycleEnd;

        LocalDate boundaryInTargetYear = LocalDate.of(targetDate.getYear(), startMonth, startDay);

        if (targetDate.isBefore(boundaryInTargetYear)) {
            // Target date is before this year's boundary; it belongs to the previous year's cycle
            cycleStart = LocalDate.of(targetDate.getYear() - 1, startMonth, startDay);
        } else {
            // Target date is on or after this year's boundary; it belongs to current year's cycle
            cycleStart = boundaryInTargetYear;
        }

        cycleEnd = cycleStart.plusYears(1).minusDays(1);

        String cycleLabel = String.format("%d-%d", cycleStart.getYear(), cycleEnd.getYear());

        // 4. Save the new cycle
        PaymentCycle newCycle = PaymentCycle.builder()
                .cycleLabel(cycleLabel)
                .startDate(cycleStart)
                .endDate(cycleEnd)
                .build();

        PaymentCycle savedCycle = paymentCycleRepository.save(newCycle);

        // 5. Audit the system-generated event
        Map<String, Object> auditPayload = Map.of(
                "cycle_label", cycleLabel,
                "start_date", cycleStart.toString(),
                "end_date", cycleEnd.toString(),
                "trigger_date", targetDate.toString()
        );

        auditLogStubService.logEvent("AUTO_CREATE_CYCLE", "PaymentCycle", savedCycle.getId().toString(), auditPayload, null);

        log.info("Successfully provisioned new payment cycle: {} ({} to {})", cycleLabel, cycleStart, cycleEnd);
        return savedCycle;
    }
}