package com.revocart.supportnotification.repository;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.NONE,
        properties = {"eureka.client.enabled=false"}
)
@Testcontainers(disabledWithoutDocker = true)
@ActiveProfiles("local")
class WarrantyReportIT {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17-alpine");

    @Autowired
    private WarrantyRepository warrantyRepository;

    @Test
    void reportWithNoFiltersRunsAllQueries() {
        Map<String, Object> result = warrantyRepository.report(null, null);

        assertThat(result).containsKeys(
                "totalClaims", "warrantyCostTotal", "additionalChargesRecovered",
                "warrantyRefundTotal", "byResolution");
        assertThat(result.get("byResolution")).isNotNull();
    }

    @Test
    void reportWithDateFiltersRunsAllQueries() {
        Map<String, Object> result = warrantyRepository.report("2020-01-01", "2030-12-31");

        assertThat(result).containsKeys(
                "totalClaims", "warrantyCostTotal", "additionalChargesRecovered",
                "warrantyRefundTotal", "byResolution");
    }
}