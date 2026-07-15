package com.sfms.config.service;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

import com.sfms.common.exception.ConfigurationResolutionException;
import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.repository.ConfigParameterRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class EffectiveDateResolverTest {

    @Mock
    private ConfigParameterRepository configParameterRepository;

    @InjectMocks
    private EffectiveDateResolver effectiveDateResolver;

    private final ConfigParameterKey TEST_KEY = ConfigParameterKey.FISCAL_YEAR_BUDGET_CAP;

    @Test
    void resolveValue_ExactDateMatch_ReturnsValue() {
        LocalDate targetDate = LocalDate.of(2025, 1, 1);
        ConfigParameter mockParam = ConfigParameter.builder()
                .parameterKey(TEST_KEY)
                .effectiveFrom(targetDate)
                .value(new BigDecimal("1000.00"))
                .build();

        when(configParameterRepository.findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                eq(TEST_KEY), eq(targetDate))).thenReturn(Optional.of(mockParam));

        BigDecimal result = effectiveDateResolver.resolveValue(TEST_KEY, targetDate);

        assertEquals(new BigDecimal("1000.00"), result);
    }

    @Test
    void resolveValue_MostRecentPriorDateMatch_ReturnsValue() {
        LocalDate dbEffectiveDate = LocalDate.of(2024, 1, 1);
        LocalDate targetQueryDate = LocalDate.of(2024, 6, 15); // Querying mid-year

        ConfigParameter mockParam = ConfigParameter.builder()
                .parameterKey(TEST_KEY)
                .effectiveFrom(dbEffectiveDate)
                .value(new BigDecimal("1000.00"))
                .build();

        when(configParameterRepository.findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                eq(TEST_KEY), eq(targetQueryDate))).thenReturn(Optional.of(mockParam));

        BigDecimal result = effectiveDateResolver.resolveValue(TEST_KEY, targetQueryDate);

        assertEquals(new BigDecimal("1000.00"), result);
    }

    @Test
    void resolveValue_NoValueExistsYet_ThrowsException() {
        LocalDate targetDate = LocalDate.of(2020, 1, 1);

        when(configParameterRepository.findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                eq(TEST_KEY), eq(targetDate))).thenReturn(Optional.empty());

        assertThrows(ConfigurationResolutionException.class, () -> {
            effectiveDateResolver.resolveValue(TEST_KEY, targetDate);
        });
    }

    @Test
    void resolveValue_FutureDatedEntry_NotYetInEffect_ThrowsException() {
        // Assume there is a config set for 2026, but we are querying for 2025.
        // The repository should return empty because 2026 > 2025.
        LocalDate targetQueryDate = LocalDate.of(2025, 1, 1);

        when(configParameterRepository.findTopByParameterKeyAndEffectiveFromLessThanEqualOrderByEffectiveFromDesc(
                eq(TEST_KEY), eq(targetQueryDate))).thenReturn(Optional.empty());

        assertThrows(ConfigurationResolutionException.class, () -> {
            effectiveDateResolver.resolveValue(TEST_KEY, targetQueryDate);
        });
    }
}