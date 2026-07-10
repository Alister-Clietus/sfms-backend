package com.sfms.db;


import static org.junit.jupiter.api.Assertions.assertTrue;

import com.sfms.sfmsbackend.common.BasePostgresIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class FlywayMigrationIntegrationTest extends BasePostgresIntegrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void migrationsApplyCleanly() {
        // If the application context loads and we reach this point, Flyway has successfully run.
        // We verify by checking if the tables actually exist in the schema.

        Integer usersTableExists = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = 'users'", Integer.class);

        Integer configTableExists = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM information_schema.tables WHERE table_name = 'config_parameters'", Integer.class);

        assertTrue(usersTableExists != null && usersTableExists > 0, "Users table should exist after migrations");
        assertTrue(configTableExists != null && configTableExists > 0, "Config_parameters table should exist after migrations");
    }
}