package com.sfms.config.repository;


import static org.junit.jupiter.api.Assertions.assertThrows;

import com.sfms.common.BasePostgresIntegrationTest;
import com.sfms.config.entity.ConfigParameter;
import com.sfms.config.entity.ConfigParameterKey;
import com.sfms.iam.entity.RoleStatus;
import com.sfms.iam.entity.User;
import com.sfms.iam.repository.UserRepository;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class ConfigRepositoryIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired
    private ConfigParameterRepository configParameterRepository;

    @Autowired
    private UserRepository userRepository;

    private User adminUser;

    @BeforeEach
    void setUp() {
        configParameterRepository.deleteAll();
        userRepository.deleteAll();

        User user = User.builder()
                .email("admin.config@sfms.local")
                .googleSubjectId("ADMIN-CONFIG-ID-123")
                .status(RoleStatus.ACTIVE)
                .build();
        adminUser = userRepository.saveAndFlush(user);
    }

    @Test
    void whenSettingDuplicateConfigKeyOnSameDate_thenThrowDataIntegrityViolationException() {
        LocalDate effectiveDate = LocalDate.of(2024, 1, 1);

        // 1. Set configuration for Jan 1st (Success)
        ConfigParameter param1 = ConfigParameter.builder()
                .parameterKey(ConfigParameterKey.FISCAL_YEAR_BUDGET_CAP)
                .value(new BigDecimal("5000000.00"))
                .effectiveFrom(effectiveDate)
                .setBy(adminUser)
                .build();
        configParameterRepository.saveAndFlush(param1);

        // 2. Attempt to set a different value for the exact same key and date
        ConfigParameter param2 = ConfigParameter.builder()
                .parameterKey(ConfigParameterKey.FISCAL_YEAR_BUDGET_CAP)
                .value(new BigDecimal("6000000.00"))
                .effectiveFrom(effectiveDate) // Conflict
                .setBy(adminUser)
                .build();

        // 3. Verify Database uniquely constrained it (BR-002, DB-PRIN-007)
        assertThrows(DataIntegrityViolationException.class, () -> {
            configParameterRepository.saveAndFlush(param2);
        });
    }
}