package com.sfms.payment.service;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.PaymentAlreadyVerifiedException;
import com.sfms.common.exception.PaymentCycleNotFoundException;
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
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockMultipartFile;

@ExtendWith(MockitoExtension.class)
class PaymentServiceTest {

    @Mock private PaymentRepository paymentRepository;
    @Mock private PaymentCycleResolver paymentCycleResolver;
    @Mock private DocumentStorageService documentStorageService;
    @Mock private AuditLogStubService auditLogStubService;
    @Mock private UserRepository userRepository;

    @InjectMocks
    private PaymentService paymentService;

    private Contributor mockContributor;
    private User mockUser;
    private PaymentCycle mockCycle;
    private MockMultipartFile mockFile;

    @BeforeEach
    void setUp() {
        mockUser = User.builder().id(UUID.randomUUID()).build();
        mockContributor = Contributor.builder().id(UUID.randomUUID()).user(mockUser).build();
        mockCycle = PaymentCycle.builder().id(UUID.randomUUID()).cycleLabel("2025-2026").build();
        mockFile = new MockMultipartFile("screenshot", "test.png", "image/png", new byte[]{1, 2, 3});
    }

    @Test
    void submitPayment_ValidData_CreatesPendingPayment() {
        LocalDate txDate = LocalDate.of(2025, 10, 5);
        when(paymentCycleResolver.resolveCycleForDate(txDate)).thenReturn(mockCycle);
        when(documentStorageService.uploadDocument(any(), any(), any(), any(), any()))
                .thenReturn(Document.builder().id(UUID.randomUUID()).build());
        when(paymentRepository.save(any(Payment.class))).thenAnswer(i -> i.getArguments()[0]);
        when(userRepository.findById(mockUser.getId())).thenReturn(Optional.of(mockUser));

        Payment result = paymentService.submitPayment(mockContributor, new BigDecimal("1000.00"),
                txDate, "TXN-12345", mockFile, mockUser.getId());

        assertNotNull(result);
        assertEquals(PaymentStatus.PENDING_VERIFICATION, result.getStatus());
        assertEquals("TXN-12345", result.getTransactionId());
        assertEquals(mockCycle, result.getPaymentCycle());

        verify(auditLogStubService).logEvent(any(), any(), any(), any(), any());
    }

    @Test
    void submitPayment_UnresolvableCycle_ThrowsException() {
        LocalDate txDate = LocalDate.of(2025, 10, 5);
        when(paymentCycleResolver.resolveCycleForDate(txDate)).thenReturn(null);

        assertThrows(PaymentCycleNotFoundException.class, () ->
                paymentService.submitPayment(mockContributor, new BigDecimal("1000.00"), txDate, "TXN-123", mockFile, mockUser.getId())
        );
    }

    @Test
    void editPayment_VerifiedPayment_ThrowsConflictException() {
        UUID paymentId = UUID.randomUUID();
        Payment verifiedPayment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.VERIFIED)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(verifiedPayment));

        PaymentAlreadyVerifiedException exception = assertThrows(PaymentAlreadyVerifiedException.class, () ->
                paymentService.editPayment(paymentId, new BigDecimal("1500.00"), LocalDate.now(), "TXN-999", null, mockUser.getId())
        );

        assertEquals("Cannot edit this payment. Status is already VERIFIED", exception.getMessage());
    }

    @Test
    void withdrawPayment_VerifiedPayment_ThrowsConflictException() {
        UUID paymentId = UUID.randomUUID();
        Payment verifiedPayment = Payment.builder()
                .id(paymentId)
                .status(PaymentStatus.VERIFIED)
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(verifiedPayment));

        assertThrows(PaymentAlreadyVerifiedException.class, () ->
                paymentService.withdrawPayment(paymentId, mockUser.getId())
        );
    }
}
