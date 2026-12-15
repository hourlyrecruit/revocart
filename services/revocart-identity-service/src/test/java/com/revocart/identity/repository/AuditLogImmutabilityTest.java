package com.revocart.identity.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
class AuditLogImmutabilityTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    void auditRowsCannotBeUpdatedOrDeleted() {
        UUID auditId = UUID.randomUUID();
        jdbcTemplate.update(
                "INSERT INTO identity_audit_logs (id, action, metadata) VALUES (?, ?, '{}'::jsonb)",
                auditId, "USER_LOGIN");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "UPDATE identity_audit_logs SET action = 'TAMPERED' WHERE id = ?", auditId))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");

        assertThatThrownBy(() -> jdbcTemplate.update(
                "DELETE FROM identity_audit_logs WHERE id = ?", auditId))
                .isInstanceOf(DataAccessException.class)
                .hasMessageContaining("append-only");

        String storedAction = jdbcTemplate.queryForObject(
                "SELECT action FROM identity_audit_logs WHERE id = ?", String.class, auditId);
        assertThat(storedAction).isEqualTo("USER_LOGIN");
    }
}
