package com.sfms.contributor.service;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.service.ConfigurationService;
import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.repository.ContributionObligationRepository;
import com.sfms.payment.entity.PaymentCycle;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ObligationCalculatorServiceTest {

    @Mock
    private ConfigurationService configurationService;

    @Mock
    private ContributionObligationRepository obligationRepository;

    @InjectMocks
    private ObligationCalculatorService calculatorService;

    private Contributor mockContributor;
    private PaymentCycle cycle24_25;
    private PaymentCycle cycle25_26;
    private PaymentCycle cycle26_27;

    @BeforeEach
    void setUp() {
        mockContributor = Contributor.builder().id(UUID.randomUUID()).build();

        cycle24_25 = PaymentCycle.builder()
                .id(UUID.randomUUID()).cycleLabel("2024-2025").startDate(LocalDate.of(2024, 10, 1)).build();
        cycle25_26 = PaymentCycle.builder()
                .id(UUID.randomUUID()).cycleLabel("2025-2026").startDate(LocalDate.of(2025, 10, 1)).build();
        cycle26_27 = PaymentCycle.builder()
                .id(UUID.randomUUID()).cycleLabel("2026-2027").startDate(LocalDate.of(2026, 10, 1)).build();
    }

    @Test
    void calculateAndPersistObligation_HistoricalTier1_Applies500() {
        when(obligationRepository.findByContributorIdAndPaymentCycleId(any(), any())).thenReturn(Optional.empty());
        when(configurationService.getParameterValueAsOfDate(eq(ConfigParameterKey.CONTRIBUTION_RATE), eq(LocalDate.of(2024, 10, 1))))
                .thenReturn(Optional.of(new BigDecimal("500.00")));

        when(obligationRepository.save(any(ContributionObligation.class))).thenAnswer(i -> i.getArguments()[0]);

        ContributionObligation result = calculatorService.calculateAndPersistObligation(mockContributor, cycle24_25);
        assertEquals(new BigDecimal("500.00"), result.getAmount());
    }

    @Test
    void calculateAndPersistObligation_MidTier2_Applies1000() {
        when(obligationRepository.findByContributorIdAndPaymentCycleId(any(), any())).thenReturn(Optional.empty());
        when(configurationService.getParameterValueAsOfDate(eq(ConfigParameterKey.CONTRIBUTION_RATE), eq(LocalDate.of(2025, 10, 1))))
                .thenReturn(Optional.of(new BigDecimal("1000.00")));

        when(obligationRepository.save(any(ContributionObligation.class))).thenAnswer(i -> i.getArguments()[0]);

        ContributionObligation result = calculatorService.calculateAndPersistObligation(mockContributor, cycle25_26);
        assertEquals(new BigDecimal("1000.00"), result.getAmount());
    }

    @Test
    void calculateAndPersistObligation_FutureTier3_Applies2000() {
        when(obligationRepository.findByContributorIdAndPaymentCycleId(any(), any())).thenReturn(Optional.empty());
        when(configurationService.getParameterValueAsOfDate(eq(ConfigParameterKey.CONTRIBUTION_RATE), eq(LocalDate.of(2026, 10, 1))))
                .thenReturn(Optional.of(new BigDecimal("2000.00")));

        when(obligationRepository.save(any(ContributionObligation.class))).thenAnswer(i -> i.getArguments()[0]);

        ContributionObligation result = calculatorService.calculateAndPersistObligation(mockContributor, cycle26_27);
        assertEquals(new BigDecimal("2000.00"), result.getAmount());
    }

    @Test
    void calculateAndPersistObligation_Idempotency_ReturnsExisting() {
        ContributionObligation existing = ContributionObligation.builder()
                .amount(new BigDecimal("500.00")).build();

        when(obligationRepository.findByContributorIdAndPaymentCycleId(mockContributor.getId(), cycle24_25.getId()))
                .thenReturn(Optional.of(existing));

        ContributionObligation result = calculatorService.calculateAndPersistObligation(mockContributor, cycle24_25);

        assertEquals(new BigDecimal("500.00"), result.getAmount());
        verify(configurationService, never()).getParameterValueAsOfDate(any(), any());
        verify(obligationRepository, never()).save(any());
    }
}