package com.sfms.contributor.controller;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.sfms.common.BasePostgresIntegrationTest;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.config.service.ConfigurationService;
import com.sfms.contributor.repository.ContributionObligationRepository;
import com.sfms.contributor.repository.ContributorRepository;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.security.UserPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class ContributorIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ContributorRepository contributorRepository;

    @Autowired
    private ContributionObligationRepository obligationRepository;

    @Autowired
    private ConfigurationService configurationService;

    @BeforeEach
    void setUp() {
        contributorRepository.deleteAll();
        obligationRepository.deleteAll();

        // Seed necessary config for the PaymentCycleResolver & ObligationCalculator
        configurationService.setParameter(ConfigParameterKey.CYCLE_START_MONTH_DAY, new BigDecimal("10.01"), LocalDate.of(2020, 1, 1), null);
        configurationService.setParameter(ConfigParameterKey.CONTRIBUTION_RATE, new BigDecimal("1000.00"), LocalDate.of(2020, 1, 1), null);
    }

    @Test
    void testBulkImport_CreatesContributorsAndObligations() throws Exception {
        UserPrincipal adminUser = UserPrincipal.create(UUID.randomUUID(), "admin@sfms.local", RoleStatus.ACTIVE, List.of("ADMIN"));

        // Mock a 2-row CSV
        String csvContent = "email,displayName,joinDate\n" +
                "alumni1@example.com,John Doe,2024-01-15\n" +
                "alumni2@example.com,Jane Smith,2024-02-20";

        MockMultipartFile file = new MockMultipartFile("file", "contributors.csv", "text/csv", csvContent.getBytes());

        mockMvc.perform(multipart("/api/v1/contributors/bulk-import")
                        .file(file)
                        .with(user(adminUser)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data.length()").value(2));

        // Validate DB states
        assertEquals(2, contributorRepository.count(), "Two contributors should be provisioned");
        assertEquals(2, obligationRepository.count(), "Two initial obligations should be calculated");
    }
}