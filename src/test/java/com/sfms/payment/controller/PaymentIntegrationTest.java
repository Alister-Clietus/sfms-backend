package com.sfms.payment.controller;


import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.sfms.common.BasePostgresIntegrationTest;
import com.sfms.contributor.entity.Contributor;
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
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class PaymentIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired private MockMvc mockMvc;
    @Autowired private UserRepository userRepository;
    @Autowired private ContributorRepository contributorRepository;
    @Autowired private PaymentCycleRepository paymentCycleRepository;
    @Autowired private PaymentRepository paymentRepository;

    private User testUser;
    private UserPrincipal testPrincipal;
    private PaymentCycle testCycle;
    private Contributor testContributor;

    @BeforeEach
    void setUp() {
        paymentRepository.deleteAll();
        contributorRepository.deleteAll();
        userRepository.deleteAll();
        paymentCycleRepository.deleteAll();

        testUser = userRepository.save(User.builder()
                .email("contributor@test.com")
                .googleSubjectId("google-sub-123")
                .status(RoleStatus.ACTIVE)
                .build());

        testContributor = contributorRepository.save(Contributor.builder()
                .user(testUser)
                .joinDate(LocalDate.of(2025, 1, 1))
                .build());

        testCycle = paymentCycleRepository.save(PaymentCycle.builder()
                .cycleLabel("2025-2026")
                .startDate(LocalDate.of(2025, 10, 1))
                .endDate(LocalDate.of(2026, 9, 30))
                .build());

        testPrincipal = UserPrincipal.create(testUser.getId(), testUser.getEmail(), RoleStatus.ACTIVE, List.of("CONTRIBUTOR"));
    }

    @Test
    void testFullPaymentLifecycle_Submit_Fetch_ConflictOnEdit() throws Exception {
        // 1. Submit Payment (Multipart POST)
        // Note: Using a valid PNG magic number so FileValidationService passes it.
        byte[] realPngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};
        MockMultipartFile screenshot = new MockMultipartFile("screenshot", "receipt.png", "image/png", realPngBytes);

        String responseStr = mockMvc.perform(multipart("/payments")
                        .file(screenshot)
                        .param("amount", "1000.00")
                        .param("transactionDate", "2025-11-15") // Falls inside testCycle
                        .param("transactionId", "BANK-REF-999")
                        .with(user(testPrincipal)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.status").value("PENDING_VERIFICATION"))
                .andReturn().getResponse().getContentAsString();

        // 2. Extract ID
        String paymentIdStr = responseStr.substring(responseStr.indexOf("\"id\":\"") + 6, responseStr.indexOf("\"", responseStr.indexOf("\"id\":\"") + 6));
        UUID paymentId = UUID.fromString(paymentIdStr);

        // 3. Fetch Own Payments
        mockMvc.perform(get("/payments/me").with(user(testPrincipal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data[0].id").value(paymentIdStr));

        // 4. Manually update DB status to simulate Admin Verification (Day 10 preview)
        Payment payment = paymentRepository.findById(paymentId).orElseThrow();
        payment.setStatus(PaymentStatus.VERIFIED);
        paymentRepository.save(payment);

        // 5. Attempt to Edit Verified Payment (Expect 409 Conflict)
        mockMvc.perform(multipart(HttpMethod.PUT, "/payments/" + paymentId)
                        .param("amount", "1500.00")
                        .param("transactionDate", "2025-11-15")
                        .param("transactionId", "BANK-REF-999-NEW")
                        .with(user(testPrincipal)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").value("Cannot edit this payment. Status is already VERIFIED"));
    }
}
