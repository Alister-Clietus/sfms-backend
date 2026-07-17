package com.sfms.payment.controller;

import com.sfms.common.response.ApiResponse;
import com.sfms.contributor.entity.Contributor;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.iam.service.OwnershipAuthorizationService;
import com.sfms.payment.dto.PaymentResponse;
import com.sfms.payment.entity.Payment;
import com.sfms.payment.service.PaymentService;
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

        // Resolve the submitter's own contributor profile
        Contributor contributor = ownershipAuthService.getOwnContributorProfile(currentUser.getId());

        Payment payment = paymentService.submitPayment(
                contributor, amount, transactionDate, transactionId, screenshot, currentUser.getId()
        );

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(mapToResponse(payment), "Payment submitted successfully and is pending verification."));
    }

    @Operation(summary = "Get current user's payment history")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @GetMapping("/me")
    public ResponseEntity<ApiResponse<List<PaymentResponse>>> getMyPayments(
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Contributor contributor = ownershipAuthService.getOwnContributorProfile(currentUser.getId());
        List<PaymentResponse> responses = paymentService.getPaymentsForContributor(contributor.getId())
                .stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(responses));
    }

    @Operation(summary = "Get specific payment details")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<PaymentResponse>> getPayment(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Payment payment = paymentService.getPaymentById(id);

        // SEC-012: Reusing Day 6's object-level auth logic. If this throws, it yields a 404.
        ownershipAuthService.getContributorIfAuthorized(payment.getContributor().getId(), currentUser);

        return ResponseEntity.ok(ApiResponse.success(mapToResponse(payment)));
    }

    @Operation(
            summary = "Edit a pending payment",
            description = "Replaces metadata and optionally the screenshot. Will return 409 Conflict if payment is already verified."
    )
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Payment updated"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Payment is not in PENDING_VERIFICATION state")
    })
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @PutMapping(value = "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<ApiResponse<PaymentResponse>> editPayment(
            @PathVariable UUID id,
            @RequestParam("amount") BigDecimal amount,
            @RequestParam("transactionDate") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate transactionDate,
            @RequestParam("transactionId") String transactionId,
            @RequestParam(value = "screenshot", required = false) MultipartFile screenshot,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Payment payment = paymentService.getPaymentById(id);

        // Enforce ownership
        ownershipAuthService.getContributorIfAuthorized(payment.getContributor().getId(), currentUser);

        Payment updatedPayment = paymentService.editPayment(
                id, amount, transactionDate, transactionId, screenshot, currentUser.getId()
        );

        return ResponseEntity.ok(ApiResponse.success(mapToResponse(updatedPayment), "Payment updated successfully."));
    }

    @Operation(summary = "Withdraw (delete) a pending payment")
    @ApiResponses(value = {
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "200", description = "Payment withdrawn"),
            @io.swagger.v3.oas.annotations.responses.ApiResponse(responseCode = "409", description = "Payment is not in PENDING_VERIFICATION state")
    })
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @DeleteMapping("/{id}")
    public ResponseEntity<ApiResponse<Void>> withdrawPayment(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Payment payment = paymentService.getPaymentById(id);

        // Enforce ownership
        ownershipAuthService.getContributorIfAuthorized(payment.getContributor().getId(), currentUser);

        paymentService.withdrawPayment(id, currentUser.getId());

        return ResponseEntity.ok(ApiResponse.success(null, "Payment withdrawn successfully."));
    }

    // --- Mappers ---

    private PaymentResponse mapToResponse(Payment payment) {
        return PaymentResponse.builder()
                .id(payment.getId())
                .amount(payment.getAmount())
                .transactionDate(payment.getTransactionDate())
                .transactionId(payment.getTransactionId())
                .cycleLabel(payment.getPaymentCycle().getCycleLabel())
                .status(payment.getStatus())
                .screenshotDocumentId(payment.getScreenshotDocument() != null ? payment.getScreenshotDocument().getId() : null)
                .createdAt(payment.getCreatedAt())
                .build();
    }
}