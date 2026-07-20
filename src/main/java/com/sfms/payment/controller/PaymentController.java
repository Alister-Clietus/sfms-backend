package com.sfms.payment.controller;


import com.sfms.common.response.ApiResponse;
import com.sfms.contributor.entity.Contributor;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.iam.service.OwnershipAuthorizationService;
import com.sfms.payment.dto.OcrExtractionResponse;
import com.sfms.payment.dto.PaymentResponse;
import com.sfms.payment.dto.PaymentSubmissionResult;
import com.sfms.payment.entity.Payment;
import com.sfms.payment.service.PaymentService;
import com.sfms.payment.service.ocr.OcrExtractionService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/payments")
@RequiredArgsConstructor
@Tag(name = "Payment Management", description = "Endpoints for contributor payment submission and lifecycle management")
@SecurityRequirement(name = "cookieAuth")
public class PaymentController {

    private final PaymentService paymentService;
    private final OcrExtractionService ocrExtractionService;
    private final OwnershipAuthorizationService ownershipAuthService;

    @Operation(summary = "Submit a new payment with screenshot")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PaymentResponse>> submitPayment(
            @RequestParam("amount") BigDecimal amount,
            @RequestParam("transactionDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate transactionDate,
            @RequestParam("transactionId") String transactionId,
            @Parameter(description = "Payment screenshot (JPG/PNG only, max 5MB)") @RequestParam("screenshot") MultipartFile screenshot,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Contributor contributor = ownershipAuthService.getOwnContributorProfile(currentUser.getId());

        // Now receives the SubmissionResult to evaluate UC-01 A2 (Overpayment)
        PaymentSubmissionResult result = paymentService.submitPayment(
                contributor, amount, transactionDate, transactionId, screenshot, currentUser.getId()
        );

        String successMessage = result.exceedsRemaining()
                ? "Payment submitted successfully. Note: This submission exceeds your remaining balance for the cycle."
                : "Payment submitted successfully and is pending verification.";

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(mapToResponse(result.payment(), result.exceedsRemaining()), successMessage));
    }

    @Operation(
            summary = "Extract transaction details via OCR (Suggestions Only)",
            description = "Processes a receipt image and suggests amount, date, and transaction ID. " +
                    "Data returned is NOT authoritative and MUST be verified by the user before submission. " +
                    "If extraction fails, graceful fallback occurs (HTTP 200 with extractionSuccessful = false)."
    )
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @PostMapping(value = "/ocr-extract", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<OcrExtractionResponse>> extractOcrDetails(
            @RequestParam("screenshot") MultipartFile screenshot) {

        OcrExtractionResponse response = ocrExtractionService.extractPaymentDetails(screenshot);
        return ResponseEntity.ok(ApiResponse.success(response, response.message()));
    }

    // --- Unchanged Methods (Omitted implementation for brevity) ---
    // getMyPayments, getPayment, editPayment, withdrawPayment

    // --- Mappers ---

    private PaymentResponse mapToResponse(Payment payment, boolean exceedsRemaining) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .amount(payment.getAmount())
                .transactionDate(payment.getTransactionDate())
                .transactionId(payment.getTransactionId())
                .cycleLabel(payment.getPaymentCycle().getCycleLabel())
                .status(payment.getStatus())
                .screenshotDocumentId(payment.getScreenshotDocument() != null ? payment.getScreenshotDocument().getId() : null)
                .createdAt(payment.getCreatedAt())
                .exceedsRemaining(exceedsRemaining) // Day 8 flag
                .build();
    }
}