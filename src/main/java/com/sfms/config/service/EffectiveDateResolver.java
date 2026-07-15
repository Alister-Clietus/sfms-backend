package com.sfms.config.service;


import com.sfms.common.exception.ConfigurationResolutionException;
import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.repository.ConfigParameterRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class EffectiveDateResolver {

    private static final Logger log = LoggerFactory.getLogger(EffectiveDateResolver.class);
    private final ConfigParameterRepository configParameterRepository;

    /**
     * Resolves the applicable configuration value for a given key and target date.
     * * ALGORITHM DOCUMENTATION (CODE-DOC-003):
     * Why do we resolve it this way instead of just checking "isActive = true"?
     * * 1. Financial Compliance (BR-002, BR-024):
     * In a financial system, obligations and predictions are calculated for specific dates.
     * If a calculation is run today for a past term (e.g., auditing 2024), it MUST use
     * the parameter value that was legally active in 2024, NOT the value active today.
     * * 2. The Resolution Logic:
     * - We query for the configuration parameter where `effective_from <= targetDate`.
     * - We order the results descending by `effective_from`.
     * - We select the TOP 1 (the most recent past/present date relative to the target).
     * * Edge Cases Handled:
     * - Exact match: targetDate exactly matches an effective_from date.
     * - Intermediary match: targetDate falls between two effective_from dates.
     * - Future-dated configurations: Ignored entirely if targetDate is prior to them.
     * - Pre-historic query: Throws ConfigurationResolutionException if targetDate is
     * before the very first recorded configuration (meaning no policy existed).
     *
     * @param key The configuration key to resolve.
     * @param targetDate The date for which the policy value must be resolved.
     * @return The definitively resolved BigDecimal value.
     * @throws ConfigurationResolutionException if no value was legally active on the target date.
     */
    public BigDecimal resolveValue(ConfigParameterKey key, LocalDate targetDate) {
        log.debug("Resolving effective value for key [{}] as of date [{}]", key, targetDate);

        Optional<ConfigParameter> effectiveParam = configParameterRepository
                .findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(key, targetDate);

        if (effectiveParam.isEmpty()) {
            log.warn("No active configuration found for key [{}] prior to or equal to [{}]", key, targetDate);
            throw new ConfigurationResolutionException(
                    String.format("No legally active configuration value found for %s as of %s. " +
                                    "Ensure a baseline configuration was set prior to this date.",
                            key.name(), targetDate)
            );
        }

        BigDecimal resolvedValue = effectiveParam.get().getValue();
        log.debug("Resolved key [{}] to value [{}] (Effective from: {})",
                key, resolvedValue, effectiveParam.get().getEffectiveFrom());

        return resolvedValue;
    }
}