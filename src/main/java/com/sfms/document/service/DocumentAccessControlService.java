package com.sfms.document.service;

import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.document.entity.Document;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.payment.repository.PaymentRepository;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class DocumentAccessControlService {

    private static final Logger log = LoggerFactory.getLogger(DocumentAccessControlService.class);

    private final PaymentRepository paymentRepository;

    /**
     * Mandatory security gate. Evaluates role and object-level permissions.
     * SEC-012: Throws ResourceNotFoundException (404) instead of AccessDenied (403)
     * to prevent ID enumeration.
     */
    public void enforceAccess(Document document, UserPrincipal currentUser) {

        // 1. Archival Check (FILE-ARCH-DEL-002)
        // Archived documents are hidden from standard views. Only ADMIN can override.
        if (document.isArchived() && !currentUser.getRoles().contains("ADMIN")) {
            log.warn("Unauthorized attempt to access archived document ID: {} by User ID: {}", document.getId(), currentUser.getId());
            throwNotFound();
        }

        // 2. Global Read Roles
        if (currentUser.getRoles().contains("ADMIN") || currentUser.getRoles().contains("COMMITTEE_OFFICER")) {
            return; // Authorized
        }

        // 3. Contributor Object-Level Authorization (Section 25.6)
        if (currentUser.getRoles().contains("CONTRIBUTOR")) {
            enforceContributorAccess(document, currentUser);
            return;
        }

        // Default Deny
        log.warn("Access denied: User ID {} lacks required roles for Document ID {}", currentUser.getId(), document.getId());
        throwNotFound();
    }

    private void enforceContributorAccess(Document document, UserPrincipal currentUser) {
        switch (document.getDocumentType()) {
            case PAYMENT_SCREENSHOT:
                // Contributors can only view payment screenshots attached to their OWN payment records
                if ("PAYMENT".equals(document.getReferenceEntityType())) {
                    try {
                        UUID paymentId = UUID.fromString(document.getReferenceEntityId());
                        boolean ownsPayment = paymentRepository.findById(paymentId)
                                .map(payment -> payment.getContributor().getUser().getId().equals(currentUser.getId()))
                                .orElse(false);

                        if (!ownsPayment) {
                            log.warn("ABAC Violation: Contributor {} attempted to access payment {} belonging to someone else.",
                                    currentUser.getId(), paymentId);
                            throwNotFound();
                        }
                    } catch (IllegalArgumentException e) {
                        throwNotFound();
                    }
                } else if (!document.getUploadedBy().getId().equals(currentUser.getId())) {
                    // Fallback for orphaned/misc screenshots: Must be the uploader
                    throwNotFound();
                }
                break;

            case PASSBOOK_COPY:
                // Passbooks are for College payouts (Admin/Committee only). Contributors have zero access.
                log.warn("RBAC Violation: Contributor {} attempted to access a Passbook.", currentUser.getId());
                throwNotFound();

            case STUDENT_SCHOLARSHIP_FORM:
            case COLLEGE_ACK_RECEIPT:
            case OTHER_SUPPORTING_DOC:
                // Standard default: Can only see it if they uploaded it
                if (!document.getUploadedBy().getId().equals(currentUser.getId())) {
                    throwNotFound();
                }
                break;

            default:
                throwNotFound();
        }
    }

    private void throwNotFound() {
        throw new ResourceNotFoundException("Document not found or access denied.");
    }
}
