package com.sfms.payment.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.repository.ContributionObligationRepository;
import com.sfms.payment.dto.ObligationProgressResponse;
import com.sfms.payment.entity.PaymentStatus;
import com.sfms.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PaymentServiceObligationTest {

    @Mock
    private PaymentRepository paymentRepository;

    @Mock
    private ContributionObligationRepository obligationRepository;

    @InjectMocks
    private PaymentService paymentService; // Assuming other mocked dependencies are injected but unused for this specific method

    private UUID contributorId;
    private UUID cycleId;

    @BeforeEach
    void setUp() {
        contributorId = UUID.randomUUID();
        cycleId = UUID.randomUUID();

        ContributionObligation obligation = ContributionObligation.builder()
                .amount(new BigDecimal("3000.00"))
                .build();
        when(obligationRepository.findByContributorIdAndPaymentCycleId(contributorId, cycleId))
                .thenReturn(Optional.of(obligation));
    }

    @Test
    void getObligationProgress_ZeroPayments_ReturnsFullRemaining() {
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.VERIFIED))
                .thenReturn(BigDecimal.ZERO);
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.PENDING_VERIFICATION))
                .thenReturn(BigDecimal.ZERO);

        ObligationProgressResponse result = paymentService.getObligationProgress(contributorId, cycleId);

        assertEquals(0, new BigDecimal("3000.00").compareTo(result.remainingBalance()));
        assertFalse(result.isFullyPaid());
        assertFalse(result.hasOverpaid());
    }

    @Test
    void getObligationProgress_PartialInstallments_ReturnsRemaining() {
        // 1000 Verified, 500 Pending -> Total 1500 credited. 1500 remaining.
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.VERIFIED))
                .thenReturn(new BigDecimal("1000.00"));
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.PENDING_VERIFICATION))
                .thenReturn(new BigDecimal("500.00"));

        ObligationProgressResponse result = paymentService.getObligationProgress(contributorId, cycleId);

        assertEquals(0, new BigDecimal("1500.00").compareTo(result.remainingBalance()));
        assertEquals(0, new BigDecimal("1000.00").compareTo(result.totalVerified()));
        assertEquals(0, new BigDecimal("500.00").compareTo(result.totalPending()));
        assertFalse(result.isFullyPaid());
    }

    @Test
    void getObligationProgress_ExactMatch_FlagsFullyPaid() {
        // 3000 Verified
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.VERIFIED))
                .thenReturn(new BigDecimal("3000.00"));
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.PENDING_VERIFICATION))
                .thenReturn(BigDecimal.ZERO);

        ObligationProgressResponse result = paymentService.getObligationProgress(contributorId, cycleId);

        assertEquals(0, BigDecimal.ZERO.compareTo(result.remainingBalance()));
        assertTrue(result.isFullyPaid());
        assertFalse(result.hasOverpaid());
    }

    @Test
    void getObligationProgress_Overpayment_FlagsOverpaid_MatchesUC01A2() {
        // Obligation is 3000. Contributor submitted 3500.
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.VERIFIED))
                .thenReturn(new BigDecimal("3500.00"));
        when(paymentRepository.sumAmountByContributorAndCycleAndStatus(contributorId, cycleId, PaymentStatus.PENDING_VERIFICATION))
                .thenReturn(BigDecimal.ZERO);

        ObligationProgressResponse result = paymentService.getObligationProgress(contributorId, cycleId);

        assertEquals(0, BigDecimal.ZERO.compareTo(result.remainingBalance())); // Floor at 0
        assertTrue(result.isFullyPaid());
        assertTrue(result.hasOverpaid(), "UC-01 A2: Overpayment must be explicitly flagged.");
    }
}
