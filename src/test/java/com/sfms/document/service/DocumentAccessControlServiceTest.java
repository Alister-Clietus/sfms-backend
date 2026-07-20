package com.sfms.document.service;


import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.Contributor;
import com.sfms.document.entity.Document;
import com.sfms.document.entity.DocumentType;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.payment.entity.Payment;
import com.sfms.payment.repository.PaymentRepository;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DocumentAccessControlServiceTest {

    @Mock
    private PaymentRepository paymentRepository;

    @InjectMocks
    private DocumentAccessControlService accessControlService;

    private UUID contributorUserId;
    private UserPrincipal contributorPrincipal;

    private UUID adminUserId;
    private UserPrincipal adminPrincipal;

    private User uploaderUser;

    @BeforeEach
    void setUp() {
        contributorUserId = UUID.randomUUID();
        contributorPrincipal = UserPrincipal.create(contributorUserId, "contributor@test.com", RoleStatus.ACTIVE, List.of("CONTRIBUTOR"));

        adminUserId = UUID.randomUUID();
        adminPrincipal = UserPrincipal.create(adminUserId, "admin@test.com", RoleStatus.ACTIVE, List.of("ADMIN"));

        uploaderUser = User.builder().id(contributorUserId).build();
    }

    @Test
    void enforceAccess_Admin_AlwaysAllowed() {
        Document document = Document.builder()
                .documentType(DocumentType.PASSBOOK_COPY)
                .uploadedBy(User.builder().id(UUID.randomUUID()).build())
                .build();

        // Admin can access any document type, regardless of uploader
        assertDoesNotThrow(() -> accessControlService.enforceAccess(document, adminPrincipal));
    }

    @Test
    void enforceAccess_ArchivedDocument_AdminAllowed_ContributorDenied() {
        Document archivedDoc = Document.builder()
                .documentType(DocumentType.PAYMENT_SCREENSHOT)
                .uploadedBy(uploaderUser)
                .archivedAt(java.time.Instant.now())
                .build();

        // Admin overrides archival block (FILE-ARCH-DEL-002)
        assertDoesNotThrow(() -> accessControlService.enforceAccess(archivedDoc, adminPrincipal));

        // Contributor gets 404 (SEC-012)
        assertThrows(ResourceNotFoundException.class,
                () -> accessControlService.enforceAccess(archivedDoc, contributorPrincipal));
    }

    @Test
    void enforceAccess_PassbookCopy_ContributorDenied() {
        Document passbook = Document.builder()
                .documentType(DocumentType.PASSBOOK_COPY)
                .uploadedBy(uploaderUser) // Even if they somehow uploaded it
                .build();

        // Contributor role explicitly forbidden from PASSBOOK_COPY
        assertThrows(ResourceNotFoundException.class,
                () -> accessControlService.enforceAccess(passbook, contributorPrincipal));
    }

    @Test
    void enforceAccess_OwnPaymentScreenshot_Allowed() {
        UUID paymentId = UUID.randomUUID();
        Document screenshot = Document.builder()
                .documentType(DocumentType.PAYMENT_SCREENSHOT)
                .referenceEntityType("PAYMENT")
                .referenceEntityId(paymentId.toString())
                .uploadedBy(uploaderUser)
                .build();

        Payment ownPayment = Payment.builder()
                .id(paymentId)
                .contributor(Contributor.builder().user(User.builder().id(contributorUserId).build()).build())
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(ownPayment));

        assertDoesNotThrow(() -> accessControlService.enforceAccess(screenshot, contributorPrincipal));
    }

    @Test
    void enforceAccess_OtherContributorsPaymentScreenshot_Denied() {
        UUID paymentId = UUID.randomUUID();
        Document screenshot = Document.builder()
                .documentType(DocumentType.PAYMENT_SCREENSHOT)
                .referenceEntityType("PAYMENT")
                .referenceEntityId(paymentId.toString())
                .uploadedBy(User.builder().id(UUID.randomUUID()).build()) // Uploaded by someone else
                .build();

        Payment otherPayment = Payment.builder()
                .id(paymentId)
                .contributor(Contributor.builder().user(User.builder().id(UUID.randomUUID()).build()).build()) // Owned by someone else
                .build();

        when(paymentRepository.findById(paymentId)).thenReturn(Optional.of(otherPayment));

        assertThrows(ResourceNotFoundException.class,
                () -> accessControlService.enforceAccess(screenshot, contributorPrincipal));
    }
}