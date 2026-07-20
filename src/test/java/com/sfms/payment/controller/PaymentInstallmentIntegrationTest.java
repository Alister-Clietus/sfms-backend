package com.sfms.payment.controller;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sfms.common.BasePostgresIntegrationTest;
import com.sfms.contributor.entity.ContributionObligation;
import com.sfms.contributor.entity.Contributor;
import com.sfms.contributor.repository.ContributionObligationRepository;
import com.sfms.contributor.repository.ContributorRepository;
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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class PaymentInstallmentIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ContributorRepository contributorRepository;
    @Autowired private PaymentCycleRepository paymentCycleRepository;
    @Autowired private PaymentRepository paymentRepository;
    @Autowired private ContributionObligationRepository obligationRepository;

    private UserPrincipal testPrincipal;
    private MockMultipartFile dummyReceipt;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        obligationRepository.deleteAll();
        contributorRepository.deleteAll();
        userRepository.deleteAll();
        paymentCycleRepository.deleteAll();

        User testUser = userRepository.save(User.builder()
                .email("multi@test.com").googleSubjectId("multi-123").status(RoleStatus.ACTIVE).build());

        Contributor testContributor = contributorRepository.save(Contributor.builder()
                .user(testUser).joinDate(LocalDate.of(2025, 1, 1)).build());

        PaymentCycle testCycle = paymentCycleRepository.save(PaymentCycle.builder()
                .cycleLabel("2025-2026").startDate(LocalDate.of(2025, 10, 1)).endDate(LocalDate.of(2026, 9, 30)).build());

        // Create 3000 Obligation
        obligationRepository.save(ContributionObligation.builder()
                .contributor(testContributor).paymentCycle(testCycle)
                .amount(new BigDecimal("3000.00")).build());

        testPrincipal = UserPrincipal.create(testUser.getId(), testUser.getEmail(), RoleStatus.ACTIVE, List.of("CONTRIBUTOR"));

        byte[] realPngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        dummyReceipt = new MockMultipartFile("screenshot", "receipt.png", "image/png", realPngBytes);
    }

    @Test
    void testMultiInstallmentObligationProgress() throws Exception {
        // 1. Submit 3 installments of 1000 each
        for (int i = 1; i <= 3; i++) {
            mockMvc.perform(multipart("/payments")
                            .file(dummyReceipt)
                            .param("amount", "1000.00")
                            .param("transactionDate", "2025-11-01")
                            .param("transactionId", "TXN-MULT-" + i)
                            .with(user(testPrincipal)))
                    .andExpect(status().isCreated());
        }

        // 2. Fetch summary -> Should be 3000 Pending, 0 Verified, isFullyPaid = true
        mockMvc.perform(get("/contributors/me/summary").with(user(testPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentCycleProgress.totalObligation").value(3000.0))
                .andExpect(jsonPath("$.data.currentCycleProgress.totalPending").value(3000.0))
                .andExpect(jsonPath("$.data.currentCycleProgress.totalVerified").value(0.0))
                .andExpect(jsonPath("$.data.currentCycleProgress.remainingBalance").value(0.0))
                .andExpect(jsonPath("$.data.currentCycleProgress.isFullyPaid").value(true));

        // 3. Admin hypothetically verifies all 3 payments (Day 11 Preview)
        List<Payment> payments = paymentRepository.findAll();
        payments.forEach(p -> p.setStatus(PaymentStatus.VERIFIED));
        paymentRepository.saveAll(payments);

        // 4. Fetch summary again -> Should be 0 Pending, 3000 Verified
        mockMvc.perform(get("/contributors/me/summary").with(user(testPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.currentCycleProgress.totalPending").value(0.0))
                .andExpect(jsonPath("$.data.currentCycleProgress.totalVerified").value(3000.0))
                .andExpect(jsonPath("$.data.currentCycleProgress.isFullyPaid").value(true));
    }
}
