package com.sfms.contributor.controller;


import com.sfms.common.response.ApiResponse;
import com.sfms.contributor.dto.ContributionObligationResponse;
import com.sfms.contributor.dto.ContributorResponse;
import com.sfms.contributor.dto.ContributorStatusUpdateRequest;
import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.service.ContributorService;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.security.UserPrincipal;
import com.sfms.iam.service.OwnershipAuthorizationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;


import com.sfms.contributor.dto.ContributorResponse;
import com.sfms.contributor.dto.ContributorSummaryResponse;
import com.sfms.payment.dto.ObligationProgressResponse;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.service.PaymentCycleResolver;
import com.sfms.payment.service.PaymentService;


@RestController
@RequestMapping("/contributors")
@RequiredArgsConstructor
@Tag(name = "Contributor Management", description = "Endpoints for managing contributor profiles and financial obligations")
@SecurityRequirement(name = "cookieAuth")
public class ContributorController {

    private final ContributorService contributorService;
    private final OwnershipAuthorizationService ownershipAuthService;
    private final UserRepository userRepository; // To fetch the full User entity for the Admin audit
    private final PaymentService paymentService;
    private final PaymentCycleResolver paymentCycleResolver;

    @Operation(summary = "Get all contributors")
    @PreAuthorize("hasRole('ADMIN')")
    @GetMapping
    public ResponseEntity<ApiResponse<List<ContributorResponse>>> getAllContributors() {
        List<ContributorResponse> responses = contributorService.getAllContributors().stream()
                .map(this::mapToResponse)
                .collect(Collectors.toList());
        return ResponseEntity.ok(ApiResponse.success(responses));
    }

    @Operation(summary = "Get authenticated user's own contributor profile")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @GetMapping("/me/summary")
    public ResponseEntity<ApiResponse<ContributorResponse>> getOwnProfile(
            @AuthenticationPrincipal UserPrincipal currentUser) {
        Contributor profile = ownershipAuthService.getOwnContributorProfile(currentUser.getId());
        return ResponseEntity.ok(ApiResponse.success(mapToResponse(profile)));
    }

    @Operation(summary = "Get specific contributor profile (Dual Auth: Admin or Owner)")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @GetMapping("/{id}")
    public ResponseEntity<ApiResponse<ContributorResponse>> getContributor(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // SEC-011, SEC-012: Object-level authorization prevents unauthorized access & enumeration
        Contributor contributor = ownershipAuthService.getContributorIfAuthorized(id, currentUser);
        return ResponseEntity.ok(ApiResponse.success(mapToResponse(contributor)));
    }

    @Operation(summary = "Get financial obligations for a specific contributor (Dual Auth)")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @GetMapping("/{id}/obligations")
    public ResponseEntity<ApiResponse<List<ContributionObligationResponse>>> getObligations(
            @PathVariable UUID id,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        // Validate ownership before fetching obligations
        ownershipAuthService.getContributorIfAuthorized(id, currentUser);

        List<ContributionObligationResponse> responses = contributorService.getObligationsForContributor(id).stream()
                .map(this::mapObligationToResponse)
                .collect(Collectors.toList());

        return ResponseEntity.ok(ApiResponse.success(responses));
    }

    @Operation(summary = "Update contributor status")
    @PreAuthorize("hasRole('ADMIN')")
    @PatchMapping("/{id}/status")
    public ResponseEntity<ApiResponse<ContributorResponse>> updateStatus(
            @PathVariable UUID id,
            @Valid @RequestBody ContributorStatusUpdateRequest request,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        User adminUser = userRepository.findById(currentUser.getId()).orElseThrow();
        Contributor updated = contributorService.updateStatus(id, request.status(), adminUser);

        return ResponseEntity.ok(ApiResponse.success(mapToResponse(updated), "Status updated successfully"));
    }

    @Operation(summary = "Bulk import synthetic contributors via CSV")
    @PreAuthorize("hasRole('ADMIN')")
    @PostMapping(value = "/bulk-import", consumes = "multipart/form-data")
    public ResponseEntity<ApiResponse<List<String>>> bulkImport(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal UserPrincipal currentUser) {

        User adminUser = userRepository.findById(currentUser.getId()).orElseThrow();
        List<String> results = contributorService.processBulkImport(file, adminUser);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.success(results, "Bulk import completed"));
    }

    @Operation(summary = "Get authenticated user's own contributor profile and current cycle progress")
    @PreAuthorize("hasAnyRole('CONTRIBUTOR', 'ADMIN')")
    @GetMapping("/me/summary")
    public ResponseEntity<ApiResponse<ContributorSummaryResponse>> getOwnProfileSummary(
            @AuthenticationPrincipal UserPrincipal currentUser) {

        Contributor profile = ownershipAuthService.getOwnContributorProfile(currentUser.getId());

        // Dynamically resolve the active financial cycle based on today's date
        PaymentCycle currentCycle = paymentCycleResolver.resolveCycleForDate(LocalDate.now());

        // Aggregate real-time obligation progress
        ObligationProgressResponse progress = paymentService.getObligationProgress(profile.getId(), currentCycle.getId());

        ContributorSummaryResponse response = ContributorSummaryResponse.builder()
                .profile(mapToResponse(profile))
                .currentCycleProgress(progress)
                .build();

        return ResponseEntity.ok(ApiResponse.success(response));
    }

    // --- Mappers ---

    private ContributorResponse mapToResponse(Contributor entity) {
        return ContributorResponse.builder()
                .id(entity.getId())
                .userId(entity.getUser().getId())
                .email(entity.getUser().getEmail())
                .displayName(entity.getUser().getDisplayName())
                .joinDate(entity.getJoinDate())
                .status(entity.getStatus())
                .build();
    }

    private ContributionObligationResponse mapObligationToResponse(ContributionObligation entity) {
        return ContributionObligationResponse.builder()
                .id(entity.getId())
                .paymentCycleId(entity.getPaymentCycle().getId())
                .cycleLabel(entity.getPaymentCycle().getCycleLabel())
                .amount(entity.getAmount())
                .generatedAt(entity.getGeneratedAt())
                .build();
    }
}