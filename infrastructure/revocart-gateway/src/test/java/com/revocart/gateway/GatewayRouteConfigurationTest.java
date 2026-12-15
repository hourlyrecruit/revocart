package com.revocart.gateway;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cloud.gateway.route.Route;
import org.springframework.cloud.gateway.route.RouteLocator;
import org.springframework.test.context.ActiveProfiles;

import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"eureka.client.enabled=false"}
)
@ActiveProfiles("local")
class GatewayRouteConfigurationTest {

    @Autowired
    private RouteLocator routeLocator;

    @Test
    void allTenApprovedBusinessServiceRoutesUseDiscoveryUris() {
        Map<String, String> routeUris = routeLocator.getRoutes()
                .collectList()
                .block()
                .stream()
                .collect(Collectors.toMap(Route::getId, r -> r.getUri().toString(), (a, b) -> a));

        assertThat(routeUris)
                .containsEntry("identity-service", "lb://revocart-identity-service")
                .containsEntry("partner-procurement-service", "lb://revocart-partner-procurement-service")
                .containsEntry("catalog-search-service", "lb://revocart-catalog-search-service")
                .containsEntry("inventory-refurb-service", "lb://revocart-inventory-refurb-service")
                .containsEntry("pricing-checkout-service", "lb://revocart-pricing-checkout-service")
                .containsEntry("order-fulfillment-service", "lb://revocart-order-fulfillment-service")
                .containsEntry("payment-service", "lb://revocart-payment-service")
                .containsEntry("operations-service", "lb://revocart-operations-service")
                .containsEntry("support-notification-service", "lb://revocart-support-notification-service")
                .containsEntry("reporting-service", "lb://revocart-reporting-service");
    }
}
