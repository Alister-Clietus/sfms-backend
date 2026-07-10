package com.sfms.config.service;


import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

public interface ConfigurationService {

    /**
     * Sets a new configuration parameter. Enforces BR-002 (no temporal overlap for same key).
     */
    ConfigParameter setParameter(ConfigParameterKey key, BigDecimal value, LocalDate effectiveFrom, UUID setByUserId);

    /**
     * Retrieves the currently active configuration value for a given key as of today.
     */
    Optional<BigDecimal> getActiveParameterValue(ConfigParameterKey key);

    /**
     * Retrieves the active configuration value for a given key as of a specific historical or future date.
     */
    Optional<BigDecimal> getParameterValueAsOfDate(ConfigParameterKey key, LocalDate targetDate);
}