package com.sfms.iam.seeder;

import java.sql.PreparedStatement;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.annotation.Profile;
import org.springframework.context.event.EventListener;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@Profile("dev")
public class BootstrapAdminSeeder {

    private static final Logger log = LoggerFactory.getLogger(BootstrapAdminSeeder.class);
    private final JdbcTemplate jdbcTemplate;

    public BootstrapAdminSeeder(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seedBootstrapAdmin() {
        log.info("Checking for Bootstrap Admin user in 'dev' profile...");

        String adminEmail = "admin@sfms.local";

        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(1) FROM users WHERE email = ?",
                Integer.class,
                adminEmail
        );

        if (count != null && count == 0) {
            log.info("Bootstrap Admin not found. Provisioning seeded admin data...");

            UUID adminUserId = UUID.randomUUID();
            UUID roleAssignmentId = UUID.randomUUID();
            Timestamp now = Timestamp.from(Instant.now());

            // 1. Insert Bootstrap Admin User
            jdbcTemplate.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO users (id, google_subject_id, email, display_name, status, created_at, updated_at) " +
                                "VALUES (?, ?, ?, ?, ?, ?, ?)"
                );
                ps.setObject(1, adminUserId);
                ps.setString(2, "DEV-BOOTSTRAP-ID-001");
                ps.setString(3, adminEmail);
                ps.setString(4, "System Administrator");
                ps.setString(5, "ACTIVE"); // Explicitly active, bypassing PENDING_ROLE_ASSIGNMENT
                ps.setTimestamp(6, now);
                ps.setTimestamp(7, now);
                return ps;
            });

            // 2. Insert Bootstrap Admin Role
            jdbcTemplate.update(connection -> {
                PreparedStatement ps = connection.prepareStatement(
                        "INSERT INTO user_roles (id, user_id, role_code, assigned_by, assigned_at) " +
                                "VALUES (?, ?, ?, ?, ?)"
                );
                ps.setObject(1, roleAssignmentId);
                ps.setObject(2, adminUserId);
                ps.setString(3, "ADMIN");
                ps.setObject(4, adminUserId); // Self-assigned for the root bootstrap
                ps.setTimestamp(5, now);
                return ps;
            });

            log.info("Bootstrap Admin provisioned successfully. (Email: {})", adminEmail);
        } else {
            log.info("Bootstrap Admin already exists. Seeding skipped.");
        }
    }
}