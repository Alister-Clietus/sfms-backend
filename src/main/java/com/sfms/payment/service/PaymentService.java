package com.sfms.payment.service;


import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.PaymentAlreadyVerifiedException;
import com.sfms.common.exception.PaymentCycleNotFoundException;
import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.entity.Contributor;
import com.sfms.document.entity.Document;
import com.sfms.document.service.DocumentStorageService;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.payment.dto.ObligationProgressResponse;
import com.sfms.payment.dto.PaymentSubmissionResult;
import com.sfms.payment.entity.Payment;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.entity.PaymentStatus;
import com.sfms.payment.repository.ContributionObligationRepository;
import com.sfms.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentCycleResolver paymentCycleResolver;
    private final DocumentStorageService documentStorageService;
    private final AuditLogStubService auditLogStubService;
    private final UserRepository userRepository;
    private final ContributionObligationRepository obligationRepository;

    /**
     * Computes real-time progress toward a specific financial cycle's obligation (FR-PAY-009).
     * Accounts for multiple installments by aggregating PENDING and VERIFIED statuses.
     */
    @Transactional(readOnly = true)
    public ObligationProgressResponse getObligationProgress(UUID contributorId, UUID cycleId) {
        // 1. Fetch baseline obligation (defaults to zero if none exists yet)
        Optional<ContributionObligation> obligationOpt =
                obligationRepository.findByContributorIdAndPaymentCycleId(contributorId, cycleId);

        BigDecimal totalObligation = obligationOpt.map(ContributionObligation::getAmount).orElse(BigDecimal.ZERO);

        // 2. Aggregate installments via optimized indexed queries
        BigDecimal totalVerified = paymentRepository.sumAmountByContributorAndCycleAndStatus(
                contributorId, cycleId, PaymentStatus.VERIFIED);

        BigDecimal totalPending = paymentRepository.sumAmountByContributorAndCycleAndStatus(
                contributorId, cycleId, PaymentStatus.PENDING_VERIFICATION);

        // 3. Compute business logic derivatives
        BigDecimal totalCredited = totalVerified.add(totalPending);
        BigDecimal remainingBalance = totalObligation.subtract(totalCredited).max(BigDecimal.ZERO);

        boolean isFullyPaid = totalCredited.compareTo(totalObligation) >= 0;
        boolean hasOverpaid = totalCredited.compareTo(totalObligation) > 0;

        return ObligationProgressResponse.builder()
                .totalObligation(totalObligation)
                .totalVerified(totalVerified)
                .totalPending(totalPending)
                .remainingBalance(remainingBalance)
                .isFullyPaid(isFullyPaid)
                .hasOverpaid(hasOverpaid)
                .build();
    }

    /**
     * Submits a new payment for verification (FR-PAY-001) and flags UC-01 A2 overpayments.
     */
    @Transactional
    public PaymentSubmissionResult submitPayment(Contributor contributor, BigDecimal amount, LocalDate transactionDate,
                                                 String transactionId, MultipartFile screenshotFile, UUID submitterUserId) {

        log.info("Initiating payment submission for Contributor ID: {}, Amount: {}", contributor.getId(), amount);

        PaymentCycle cycle = paymentCycleResolver.resolveCycleForDate(transactionDate);
        if (cycle == null) {
            throw new PaymentCycleNotFoundException("No valid cycle resolved for date: " + transactionDate);
        }

        UUID newPaymentId = UUID.randomUUID();

        Document screenshotDoc = documentStorageService.uploadDocument(
                screenshotFile, "PAYMENT_SCREENSHOT", "PAYMENT", newPaymentId.toString(), submitterUserId
        );

        Payment payment = Payment.builder()
                .id(newPaymentId)
                .contributor(contributor)
                .paymentCycle(cycle)
                .amount(amount)
                .transactionDate(transactionDate)
                .transactionId(transactionId)
                .screenshotDocument(screenshotDoc)
                .status(PaymentStatus.PENDING_VERIFICATION)
                .build();

        Payment savedPayment = paymentRepository.save(payment);

        User submitter = userRepository.findById(submitterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Submitter not found"));

        auditLogStubService.logEvent("SUBMIT_PAYMENT", "Payment", savedPayment.getId().toString(),
                Map.of("amount", amount, "cycle_label", cycle.getCycleLabel()), submitter);

        // Calculate progress immediately after save to detect overpayment (UC-01 A2 / ASM-14)
        ObligationProgressResponse progress = getObligationProgress(contributor.getId(), cycle.getId());

        if (progress.hasOverpaid()) {
            log.info("UC-01 A2: Payment submission resulted in overpayment for Contributor ID: {}", contributor.getId());
        }

        return PaymentSubmissionResult.builder()
                .payment(savedPayment)
                .exceedsRemaining(progress.hasOverpaid())
                .build();
    }

    // --- Unchanged Day 7 Methods (Omitted for brevity, assumed present in final file) ---
    // getPaymentsForContributor(UUID contributorId)
    // getPaymentById(UUID paymentId)
    // editPayment(...)
    // withdrawPayment(...)
}