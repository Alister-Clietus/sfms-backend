package com.sfms.payment.service;


import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import com.sfms.audit.service.AuditLogStubService;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.service.ConfigurationService;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.repository.PaymentCycleRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentCycleResolverTest {

    @Mock
    private PaymentCycleRepository paymentCycleRepository;

    @Mock
    private ConfigurationService configurationService;

    @Mock
    private AuditLogStubService auditLogStubService;

    @InjectMocks
    private PaymentCycleResolver resolver;

    @Test
    void resolveCycle_BeforeBoundary_ResolvesToPreviousYear() {
        LocalDate queryDate = LocalDate.of(2026, 5, 15); // May 2026

        when(paymentCycleRepository.findCycleContainingDate(queryDate)).thenReturn(Optional.empty());

        // Mock Config: Boundary is October 1st (10.01)
        when(configurationService.getParameterValueAsOfDate(eq(ConfigParameterKey.CYCLE_START_MONTH_DAY), eq(queryDate)))
                .thenReturn(Optional.of(new BigDecimal("10.01")));

        when(paymentCycleRepository.save(any(PaymentCycle.class))).thenAnswer(i -> i.getArguments()[0]);

        PaymentCycle result = resolver.resolveCycleForDate(queryDate);

        // Because May 15 is before Oct 1, it belongs to the 2025-2026 cycle
        assertEquals("2025-2026", result.getCycleLabel());
        assertEquals(LocalDate.of(2025, 10, 1), result.getStartDate());
        assertEquals(LocalDate.of(2026, 9, 30), result.getEndDate());
    }

    @Test
    void resolveCycle_OnBoundary_ResolvesToCurrentYear() {
        LocalDate queryDate = LocalDate.of(2026, 10, 1); // Exactly Oct 1, 2026

        when(paymentCycleRepository.findCycleContainingDate(queryDate)).thenReturn(Optional.empty());
        when(configurationService.getParameterValueAsOfDate(eq(ConfigParameterKey.CYCLE_START_MONTH_DAY), eq(queryDate)))
                .thenReturn(Optional.of(new BigDecimal("10.01")));
        when(paymentCycleRepository.save(any(PaymentCycle.class))).thenAnswer(i -> i.getArguments()[0]);

        PaymentCycle result = resolver.resolveCycleForDate(queryDate);

        // Because Oct 1 is the boundary, it starts the 2026-2027 cycle
        assertEquals("2026-2027", result.getCycleLabel());
        assertEquals(LocalDate.of(2026, 10, 1), result.getStartDate());
        assertEquals(LocalDate.of(2027, 9, 30), result.getEndDate());
    }
}