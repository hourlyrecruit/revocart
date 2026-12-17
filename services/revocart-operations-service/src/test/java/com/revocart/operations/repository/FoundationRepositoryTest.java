package com.revocart.operations.repository;

import com.revocart.operations.entity.CourierProvider;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@Testcontainers(disabledWithoutDocker = true)
class FoundationRepositoryTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private CourierProviderJpaRepository repository;

    @Test
    void savesAndFindsCourierProvider() {
        CourierProvider provider = new CourierProvider();
        provider.setId(UUID.randomUUID());
        provider.setCode("COURIER-1");
        provider.setName("Courier One");
        provider.setManualSelectionAllowed(true);
        provider.setAutomaticSelection(false);
        provider.setActive(true);
        provider.setCreatedAt(Instant.now());
        provider.setUpdatedAt(Instant.now());

        repository.save(provider);

        assertThat(repository.findById(provider.getId())).isPresent();
    }
}
