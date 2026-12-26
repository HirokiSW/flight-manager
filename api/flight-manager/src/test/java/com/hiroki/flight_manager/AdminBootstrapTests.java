package com.hiroki.flight_manager;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.hiroki.flight_manager.config.AdminBootstrap;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;

@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = {
        "app.jwt.secret=test-secret-that-is-at-least-32-bytes-long",
        "app.admin.email=Bootstrap.Admin@Example.org ",
        "app.admin.password=initial-admin-pass"
})
class AdminBootstrapTests {

    private static final String NORMALIZED_EMAIL = "bootstrap.admin@example.org";

    @Autowired
    private AdminBootstrap adminBootstrap;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void resetUser() {
        jdbc.update("DELETE FROM app_user WHERE email = ?", NORMALIZED_EMAIL);
        adminBootstrap.run(null);
    }

    @AfterEach
    void cleanup() {
        jdbc.update("DELETE FROM app_user WHERE email = ?", NORMALIZED_EMAIL);
    }

    @Test
    void bootstrapCreatesAdminWithNormalizedEmailAndEncodedPassword() {
        Map<String, Object> row = jdbc.queryForMap(
            "SELECT email, password_hash, account_role, created_at FROM app_user WHERE email = ?",
            NORMALIZED_EMAIL);
        assertEquals("ADMIN", row.get("account_role"));
        String hash = (String) row.get("password_hash");
        assertNotEquals("initial-admin-pass", hash);
        assertTrue(hash.startsWith("$2"));
        assertTrue(passwordEncoder.matches("initial-admin-pass", hash));
        assertNotNull(row.get("created_at"));
    }

    @Test
    void restartDoesNotOverwriteExistingAdminPasswordOrCreateDuplicate() {
        String changedHash = passwordEncoder.encode("changed-admin-pass");
        jdbc.update("UPDATE app_user SET password_hash = ? WHERE email = ?", changedHash, NORMALIZED_EMAIL);

        adminBootstrap.run(null);
        adminBootstrap.run(null);

        Integer count = jdbc.queryForObject(
            "SELECT COUNT(*) FROM app_user WHERE email = ?", Integer.class, NORMALIZED_EMAIL);
        assertEquals(1, count);
        Map<String, Object> row = jdbc.queryForMap(
            "SELECT password_hash, account_role FROM app_user WHERE email = ?", NORMALIZED_EMAIL);
        assertEquals(changedHash, row.get("password_hash"));
        assertEquals("ADMIN", row.get("account_role"));
        assertTrue(passwordEncoder.matches("changed-admin-pass", (String) row.get("password_hash")));
        assertFalse(passwordEncoder.matches("initial-admin-pass", (String) row.get("password_hash")));
    }

    @Test
    void existingCustomerWithAdminEmailIsPromotedWithoutPasswordChange() {
        jdbc.update("DELETE FROM app_user WHERE email = ?", NORMALIZED_EMAIL);
        String customerHash = passwordEncoder.encode("customer-pass");
        UUID id = UUID.randomUUID();
        jdbc.update("""
                INSERT INTO app_user (id, email, password_hash, account_role, created_at)
                VALUES (?, ?, ?, 'CUSTOMER', ?)
                """, id, NORMALIZED_EMAIL, customerHash, java.sql.Timestamp.from(Instant.now()));

        adminBootstrap.run(null);
        adminBootstrap.run(null);

        Map<String, Object> row = jdbc.queryForMap(
            "SELECT id, password_hash, account_role FROM app_user WHERE email = ?", NORMALIZED_EMAIL);
        assertEquals(id, row.get("id"));
        assertEquals(customerHash, row.get("password_hash"));
        assertEquals("ADMIN", row.get("account_role"));
    }
}
