package com.sfms.payment.service;


import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.PaymentAlreadyVerifiedException;
import com.sfms.common.exception.PaymentCycleNotFoundException;
import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.Contributor;
import com.sfms.document.entity.Document;
import com.sfms.document.service.DocumentStorageService;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.payment.entity.Payment;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.entity.PaymentStatus;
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

@Service
@RequiredArgsConstructor
public class PaymentService {

    private static final Logger log = LoggerFactory.getLogger(PaymentService.class);

    private final PaymentRepository paymentRepository;
    private final PaymentCycleResolver paymentCycleResolver;
    private final DocumentStorageService documentStorageService;
    private final AuditLogStubService auditLogStubService;
    private final UserRepository userRepository;

    /**
     * Submits a new payment for verification (FR-PAY-001).
     */
    @Transactional
    public Payment submitPayment(Contributor contributor, BigDecimal amount, LocalDate transactionDate,
                                 String transactionId, MultipartFile screenshotFile, UUID submitterUserId) {

        log.info("Initiating payment submission for Contributor ID: {}, Amount: {}", contributor.getId(), amount);

        // 1. Resolve Payment Cycle (VAL-CROSS-001)
        PaymentCycle cycle;
        try {
            cycle = paymentCycleResolver.resolveCycleForDate(transactionDate);
            if (cycle == null) {
                throw new PaymentCycleNotFoundException("No valid cycle resolved for date: " + transactionDate);
            }
        } catch (Exception e) {
            log.error("Failed to resolve payment cycle for transaction date: {}", transactionDate, e);
            throw new PaymentCycleNotFoundException("Failed to resolve payment cycle for the given transaction date.");
        }

        // 2. Pre-generate Payment ID for Document Polymorphic Linkage
        UUID newPaymentId = UUID.randomUUID();

        // 3. Upload Document using Minimal Viable Slice
        Document screenshotDoc = documentStorageService.uploadDocument(
                screenshotFile,
                "PAYMENT_SCREENSHOT",
                "PAYMENT",
                newPaymentId.toString(),
                submitterUserId
        );

        // 4. Construct and Save Payment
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

        // 5. Audit Logging
        Map<String, Object> auditPayload = Map.of(
                "amount", amount,
                "transaction_date", transactionDate.toString(),
                "transaction_id", transactionId,
                "cycle_label", cycle.getCycleLabel()
        );
        auditLogStubService.logEvent("SUBMIT_PAYMENT", "Payment", savedPayment.getId().toString(), auditPayload, submitter);

        return savedPayment;
    }

    /**
     * Retrieves all payments for a specific contributor.
     */
    @Transactional(readOnly = true)
    public List<Payment> getPaymentsForContributor(UUID contributorId) {
        return paymentRepository.findAllByContributorIdOrderByTransactionDateDesc(contributorId);
    }

    /**
     * Retrieves a single payment by ID.
     */
    @Transactional(readOnly = true)
    public Payment getPaymentById(UUID paymentId) {
        return paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Payment record not found"));
    }

    /**
     * Edits an existing payment, strictly enforcing the PENDING_VERIFICATION state guard (FR-PAY-008).
     */
    @Transactional
    public Payment editPayment(UUID paymentId, BigDecimal newAmount, LocalDate newTransactionDate,
                               String newTransactionId, MultipartFile newScreenshot, UUID updaterUserId) {

        Payment payment = getPaymentById(paymentId);

        // STATE GUARD: FR-PAY-008
        if (payment.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            log.warn("Attempt to edit non-pending payment rejected. Payment ID: {}, Status: {}", paymentId, payment.getStatus());
            throw new PaymentAlreadyVerifiedException("Cannot edit this payment. Status is already " + payment.getStatus());
        }

        payment.setAmount(newAmount);
        payment.setTransactionId(newTransactionId);

        // Only re-resolve cycle if the date actually changed
        if (!payment.getTransactionDate().equals(newTransactionDate)) {
            payment.setTransactionDate(newTransactionDate);
            try {
                PaymentCycle newCycle = paymentCycleResolver.resolveCycleForDate(newTransactionDate);
                payment.setPaymentCycle(newCycle);
            } catch (Exception e) {
                throw new PaymentCycleNotFoundException("Failed to resolve payment cycle for the new transaction date.");
            }
        }

        // Handle optional document replacement
        if (newScreenshot != null && !newScreenshot.isEmpty()) {
            Document newDoc = documentStorageService.uploadDocument(
                    newScreenshot,
                    "PAYMENT_SCREENSHOT",
                    "PAYMENT",
                    paymentId.toString(),
                    updaterUserId
            );
            payment.setScreenshotDocument(newDoc);
        }

        Payment updatedPayment = paymentRepository.save(payment);

        User updater = userRepository.findById(updaterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Updater not found"));

        auditLogStubService.logEvent("EDIT_PAYMENT", "Payment", updatedPayment.getId().toString(),
                Map.of("new_amount", newAmount, "new_status", updatedPayment.getStatus().name()), updater);

        return updatedPayment;
    }

    /**
     * Withdraws (deletes) a payment, strictly enforcing the PENDING_VERIFICATION state guard.
     */
    @Transactional
    public void withdrawPayment(UUID paymentId, UUID deleterUserId) {
        Payment payment = getPaymentById(paymentId);

        // STATE GUARD: FR-PAY-008
        if (payment.getStatus() != PaymentStatus.PENDING_VERIFICATION) {
            log.warn("Attempt to withdraw non-pending payment rejected. Payment ID: {}, Status: {}", paymentId, payment.getStatus());
            throw new PaymentAlreadyVerifiedException("Cannot withdraw this payment. Status is already " + payment.getStatus());
        }

        paymentRepository.delete(payment);

        User deleter = userRepository.findById(deleterUserId)
                .orElseThrow(() -> new ResourceNotFoundException("Deleter not found"));

        auditLogStubService.logEvent("WITHDRAW_PAYMENT", "Payment", paymentId.toString(), Map.of("action", "DELETED"), deleter);
        log.info("Payment ID {} withdrawn by User ID {}", paymentId, deleterUserId);
    }
}