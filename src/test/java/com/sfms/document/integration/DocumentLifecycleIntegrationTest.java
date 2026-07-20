package com.sfms.document.integration;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sfms.common.BasePostgresIntegrationTest;
import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.repository.ContributorRepository;
import com.sfms.document.entity.Document;
import com.sfms.document.entity.DocumentType;
import com.sfms.document.entity.DocumentVersion;
import com.sfms.document.repository.DocumentRepository;
import com.sfms.document.repository.DocumentVersionRepository;
import com.sfms.document.service.DocumentAccessControlService;
import com.sfms.document.service.DocumentVersioningService;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.payment.entity.Payment;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.entity.PaymentStatus;
import com.sfms.payment.repository.PaymentCycleRepository;
import com.sfms.payment.repository.PaymentRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.mock.web.MockMultipartFile;
import software.amazon.awssdk.services.s3.S3Client; // Mocked out since we don't want real S3 uploads in this test

@SpringBootTest
class DocumentLifecycleIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired private DocumentRepository documentRepository;
    @Autowired private DocumentVersionRepository documentVersionRepository;
    @Autowired private DocumentVersioningService documentVersioningService;
    @Autowired private DocumentAccessControlService accessControlService;
    @Autowired private UserRepository userRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private ContributorRepository contributorRepository;
    @Autowired private PaymentCycleRepository paymentCycleRepository;

    @MockBean private S3Client s3Client; // Bypass actual S3 egress

    private User testUser;
    private User adminUser;
    private Document testDocument;

    @BeforeEach
    void setUp() {
        documentVersionRepository.deleteAll();
        documentRepository.deleteAll();
        paymentRepository.deleteAll();
        contributorRepository.deleteAll();
        userRepository.deleteAll();
        paymentCycleRepository.deleteAll();

        testUser = userRepository.save(User.builder().email("uploader@test.com").googleSubjectId("sub1").status(RoleStatus.ACTIVE).build());
        adminUser = userRepository.save(User.builder().email("admin@test.com").googleSubjectId("sub2").status(RoleStatus.ACTIVE).build());

        testDocument = documentRepository.save(Document.builder()
                .documentType(DocumentType.OTHER_SUPPORTING_DOC)
                .referenceEntityType("MISC")
                .referenceEntityId("123")
                .storageKey("initial_key.png")
                .uploadedBy(testUser)
                .build());
    }

    @Test
    void testDocumentReplacementPreservesVersion_FILE_VER_001() {
        byte[] realPngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile newFile = new MockMultipartFile("file", "new_receipt.png", "image/png", realPngBytes);

        // Replace document
        Document updatedDoc = documentVersioningService.replaceDocument(testDocument.getId(), newFile, testUser.getId());

        // Validate Document was incremented
        assertEquals(2, updatedDoc.getCurrentVersionNumber());
        assertTrue(updatedDoc.getStorageKey().contains("_v2.png"));

        // Validate old version is saved
        List<DocumentVersion> versions = documentVersionRepository.findAllByDocumentIdOrderByVersionNumberDesc(testDocument.getId());
        assertEquals(1, versions.size());
        assertEquals(1, versions.get(0).getVersionNumber());
        assertEquals("initial_key.png", versions.get(0).getStorageKey());
    }

    @Test
    void testDocumentArchivalHidesFromStandardUsers_FILE_ARCH_DEL_002() {
        // Archive
        documentVersioningService.archiveDocument(testDocument.getId());

        // Check DB state (Soft Delete is verified)
        Document archivedDoc = documentRepository.findById(testDocument.getId()).orElseThrow();
        assertNotNull(archivedDoc.getArchivedAt());
        assertTrue(archivedDoc.isArchived());

        // Standard user access control throws 404
        UserPrincipal stdUser = UserPrincipal.create(testUser.getId(), testUser.getEmail(), RoleStatus.ACTIVE, List.of("CONTRIBUTOR"));
        ResourceNotFoundException ex = org.junit.jupiter.api.Assertions.assertThrows(ResourceNotFoundException.class,
                () -> accessControlService.enforceAccess(archivedDoc, stdUser));
        assertEquals("Document not found or access denied.", ex.getMessage());

        // Admin access control allows
        UserPrincipal admUser = UserPrincipal.create(adminUser.getId(), adminUser.getEmail(), RoleStatus.ACTIVE, List.of("ADMIN"));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() -> accessControlService.enforceAccess(archivedDoc, admUser));
    }

    @Test
    void testPolymorphicReferenceIntegrity_TEST_INT_003() {
        /*
         * This test compensates for the lack of a database-level Foreign Key (Section 15.6)
         * by asserting that every Document claiming to belong to a PAYMENT actually maps
         * to a valid row in the payments table.
         */

        Contributor contributor = contributorRepository.save(Contributor.builder()
                .user(testUser).joinDate(LocalDate.now()).build());
        PaymentCycle cycle = paymentCycleRepository.save(PaymentCycle.builder()
                .cycleLabel("25-26").startDate(LocalDate.now()).endDate(LocalDate.now().plusDays(1)).build());

        Payment mockPayment = paymentRepository.save(Payment.builder()
                .contributor(contributor).paymentCycle(cycle).amount(new BigDecimal("100")).transactionDate(LocalDate.now())
                .transactionId("123").status(PaymentStatus.PENDING_VERIFICATION).build());

        // 1. Valid Reference
        documentRepository.save(Document.builder()
                .documentType(DocumentType.PAYMENT_SCREENSHOT)
                .referenceEntityType("PAYMENT")
                .referenceEntityId(mockPayment.getId().toString())
                .storageKey("valid_ref.png")
                .uploadedBy(testUser)
                .build());

        // 2. The Integrity Check logic executed asynchronously/in batches in a real environment
        List<Document> paymentDocs = documentRepository.findAll()
                .stream().filter(d -> "PAYMENT".equals(d.getReferenceEntityType())).toList();

        for (Document doc : paymentDocs) {
            UUID linkedPaymentId = UUID.fromString(doc.getReferenceEntityId());
            boolean paymentExists = paymentRepository.existsById(linkedPaymentId);
            assertTrue(paymentExists, "Polymorphic Integrity Violation: Document ID " + doc.getId()
                    + " references non-existent Payment ID " + linkedPaymentId);
        }
    }
}