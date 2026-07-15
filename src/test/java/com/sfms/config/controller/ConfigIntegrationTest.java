package com.sfms.config.controller;


import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.sfms.common.BasePostgresIntegrationTest;
import com.sfms.config.dto.ConfigParameterRequest;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.security.UserPrincipal;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@AutoConfigureMockMvc
class ConfigIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private ObjectMapper objectMapper;

    private UserPrincipal buildMockUser(String role) {
        return UserPrincipal.create(
                UUID.randomUUID(), "test@example.com", RoleStatus.ACTIVE, List.of(role)
        );
    }

    @Test
    void testConfigSetAndResolve_RoundTrip() throws Exception {
        UserPrincipal adminUser = buildMockUser("ADMIN");
        LocalDate effectiveDate = LocalDate.of(2026, 4, 1);

        ConfigParameterRequest request = new ConfigParameterRequest(
                ConfigParameterKey.APPLICATION_LATE_FEE_PENALTY,
                new BigDecimal("50.00"),
                effectiveDate
        );

        // 1. Post new config (Authorized)
        mockMvc.perform(post("/api/v1/config/parameters")
                        .with(user(adminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.value").value(50.0));

        // 2. Query for date BEFORE effective date (Should fail / 422 Unprocessable Entity)
        mockMvc.perform(get("/api/v1/config/parameters/APPLICATION_LATE_FEE_PENALTY/effective?date=2026-03-01")
                        .with(user(adminUser)))
                .andExpect(status().isUnprocessableEntity());

        // 3. Query for exact effective date (Should succeed)
        mockMvc.perform(get("/api/v1/config/parameters/APPLICATION_LATE_FEE_PENALTY/effective?date=2026-04-01")
                        .with(user(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(50.0));

        // 4. Query for future date (Should resolve to the latest past date, which is 2026-04-01)
        mockMvc.perform(get("/api/v1/config/parameters/APPLICATION_LATE_FEE_PENALTY/effective?date=2026-12-31")
                        .with(user(adminUser)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").value(50.0));
    }

    @Test
    void testNonAdminCannotPostConfig_Throws403() throws Exception {
        UserPrincipal nonAdminUser = buildMockUser("CONTRIBUTOR");

        ConfigParameterRequest request = new ConfigParameterRequest(
                ConfigParameterKey.MAX_SCHOLARSHIP_DISBURSEMENT_LIMIT,
                new BigDecimal("5000.00"),
                LocalDate.now()
        );

        mockMvc.perform(post("/api/v1/config/parameters")
                        .with(user(nonAdminUser))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isForbidden()); // AUTHZ-009 validation
    }
}
