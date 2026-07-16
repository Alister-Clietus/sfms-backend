package com.sfms.contributor.service;


import com.opencsv.CSVReader;
import com.opencsv.exceptions.CsvValidationException;
import com.sfms.audit.service.AuditLogStubService;
import com.sfms.common.exception.ResourceNotFoundException;
import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.entity.ContributorStatus;
import com.sfms.contributor.repository.ContributionObligationRepository;
import com.sfms.contributor.repository.ContributorRepository;
import com.sfms.iam.entity.RoleCode;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import com.sfms.iam.repository.UserRoleRepository;
import com.sfms.payment.entity.PaymentCycle;
import com.sfms.payment.service.PaymentCycleResolver;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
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
public class ContributorService {

    private static final Logger log = LoggerFactory.getLogger(ContributorService.class);

    private final ContributorRepository contributorRepository;
    private final UserRepository userRepository;
    private final UserRoleRepository userRoleRepository;
    private final ContributionObligationRepository obligationRepository;
    private final PaymentCycleResolver paymentCycleResolver;
    private final ObligationCalculatorService obligationCalculatorService;
    private final AuditLogStubService auditLogStubService;

    @Transactional(readOnly = true)
    public Contributor getProfileByUserId(UUID userId) {
        return contributorRepository.findByUserId(userId)
                .orElseThrow(() -> new ResourceNotFoundException("Contributor profile not found for the given user."));
    }

    @Transactional(readOnly = true)
    public List<Contributor> getAllContributors() {
        return contributorRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<ContributionObligation> getObligationsForContributor(UUID contributorId) {
        return obligationRepository.findAllByContributorIdOrderByGeneratedAtDesc(contributorId);
    }

    @Transactional
    public Contributor updateStatus(UUID contributorId, ContributorStatus newStatus, User adminUser) {
        Contributor contributor = contributorRepository.findById(contributorId)
                .orElseThrow(() -> new ResourceNotFoundException("Contributor not found"));

        ContributorStatus oldStatus = contributor.getStatus();
        contributor.setStatus(newStatus);
        Contributor savedContributor = contributorRepository.save(contributor);

        // Audit the manual status change
        auditLogStubService.logEvent("UPDATE_CONTRIBUTOR_STATUS", "Contributor", contributorId.toString(),
                Map.of("old_status", oldStatus.name(), "new_status", newStatus.name()), adminUser);

        return savedContributor;
    }

    /**
     * FR-CM-006: Processes a bulk CSV import to provision initial synthetic test contributors.
     * Note: CSV Format expected: email,displayName,joinDate(YYYY-MM-DD)
     * * @param file The uploaded CSV file.
     * @param adminUser The administrator performing the import.
     * @return A list of successfully imported summary strings for the frontend feedback.
     */
    @Transactional
    public List<String> processBulkImport(MultipartFile file, User adminUser) {
        List<String> results = new ArrayList<>();
        int successCount = 0;
        int failCount = 0;

        try (InputStream is = file.getInputStream();
             CSVReader csvReader = new CSVReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {

            String[] headers = csvReader.readNext(); // Skip header row
            if (headers == null || headers.length < 3) {
                throw new IllegalArgumentException("Invalid CSV format. Expected: email, displayName, joinDate");
            }

            String[] line;
            while ((line = csvReader.readNext()) != null) {
                try {
                    String email = line[0].trim();
                    String displayName = line[1].trim();
                    LocalDate joinDate = LocalDate.parse(line[2].trim());

                    onboardSingleContributor(email, displayName, joinDate, adminUser);

                    results.add("Success: Onboarded " + email);
                    successCount++;
                } catch (Exception e) {
                    log.warn("Failed to import CSV row. Data: {}. Error: {}", line, e.getMessage());
                    results.add("Failed: Row data [" + String.join(",", line) + "] - Error: " + e.getMessage());
                    failCount++;
                }
            }
        } catch (Exception e) {
            log.error("Fatal error processing CSV bulk import", e);
            throw new RuntimeException("Failed to read CSV file: " + e.getMessage());
        }

        log.info("Bulk import completed. Success: {}, Failed: {}", successCount, failCount);
        return results;
    }

    private void onboardSingleContributor(String email, String displayName, LocalDate joinDate, User adminUser) {
        // 1. Create User (Synthetic provision since they haven't logged in via Google yet)
        User user = userRepository.findByEmail(email).orElseGet(() -> {
            User newUser = User.builder()
                    .email(email)
                    .googleSubjectId("SYNTHETIC-" + UUID.randomUUID().toString().substring(0, 8))
                    .displayName(displayName)
                    .status(RoleStatus.ACTIVE)
                    .build();
            return userRepository.save(newUser);
        });

        // 2. Assign CONTRIBUTOR Role (if not present)
        if (!userRoleRepository.existsByUserIdAndName(user.getId(), RoleCode.CONTRIBUTOR)) {
            userRoleRepository.save(com.sfms.sfmsbackend.iam.entity.UserRole.builder()
                    .user(user)
                    .name(RoleCode.CONTRIBUTOR)
                    .assignedBy(adminUser)
                    .build());
        }

        // 3. Create Contributor Profile
        if (contributorRepository.existsByUserId(user.getId())) {
            throw new IllegalStateException("Contributor profile already exists for " + email);
        }

        Contributor contributor = Contributor.builder()
                .user(user)
                .joinDate(joinDate)
                .status(ContributorStatus.ACTIVE)
                .build();
        contributorRepository.save(contributor);

        // 4. Generate Initial Obligation based on current date
        PaymentCycle currentCycle = paymentCycleResolver.resolveCycleForDate(LocalDate.now());
        obligationCalculatorService.calculateAndPersistObligation(contributor, currentCycle);
    }
}