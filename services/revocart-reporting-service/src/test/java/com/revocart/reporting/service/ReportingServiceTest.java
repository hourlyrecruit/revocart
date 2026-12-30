package com.revocart.reporting.service;
import com.revocart.common.observability.RevocartRestClients;

import com.revocart.reporting.dto.response.Overview;
import com.revocart.reporting.dto.response.Section;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class ReportingServiceTest {

    private static final String TOKEN = "test-internal-token";

    @Test
    void overviewAggregatesOwningServiceStatistics() {
        RestClient.Builder builder = RevocartRestClients.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectOk(server, "http://identity.test/internal/v1/identity/stats", "{\"totalUsers\":10,\"buyers\":8}");
        expectOk(server, "http://catalog.test/internal/v1/catalog/stats", "{\"totalProducts\":5}");
        expectOk(server, "http://inventory.test/internal/v1/inventory/stats", "{\"availableDevices\":3}");
        expectOk(server, "http://orders.test/internal/v1/orders/stats", "{\"totalOrders\":4}");
        expectOk(server, "http://payments.test/internal/v1/payments/stats", "{\"purchaseRevenue\":1000}");
        expectOk(server, "http://operations.test/internal/v1/selling-requests/stats", "{\"completedRequests\":1}");
        expectOk(server, "http://support.test/internal/v1/support/stats", "{\"openTickets\":0}");
        expectOk(server, "http://support.test/internal/v1/notifications/stats", "{\"totalNotifications\":2}");

        ReportingService service = newService(builder);

        Overview overview = service.overview();

        assertThat(overview.degraded()).isFalse();
        assertThat(overview.sections()).hasSize(8);
        assertThat(overview.sections().get("customers").available()).isTrue();
        assertThat(overview.sections().get("customers").data()).containsEntry("buyers", 8);
        assertThat(overview.sections().get("inventory").data()).containsEntry("availableDevices", 3);
        assertThat(overview.sections().get("acquisitions").data()).containsEntry("completedRequests", 1);
        server.verify();
    }

    @Test
    void overviewMarksDegradedServiceSectionWithoutFailingWholeReport() {
        RestClient.Builder builder = RevocartRestClients.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        expectOk(server, "http://identity.test/internal/v1/identity/stats", "{\"buyers\":8}");
        expectOk(server, "http://catalog.test/internal/v1/catalog/stats", "{\"totalProducts\":5}");
        server.expect(once(), requestTo("http://inventory.test/internal/v1/inventory/stats"))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Token", TOKEN))
                .andRespond(withServerError());
        expectOk(server, "http://orders.test/internal/v1/orders/stats", "{\"totalOrders\":4}");
        expectOk(server, "http://payments.test/internal/v1/payments/stats", "{\"purchaseRevenue\":1000}");
        expectOk(server, "http://operations.test/internal/v1/selling-requests/stats", "{\"completedRequests\":1}");
        expectOk(server, "http://support.test/internal/v1/support/stats", "{\"openTickets\":0}");
        expectOk(server, "http://support.test/internal/v1/notifications/stats", "{\"totalNotifications\":2}");

        Overview overview = newService(builder).overview();

        assertThat(overview.degraded()).isTrue();
        Section inventory = overview.sections().get("inventory");
        assertThat(inventory.available()).isFalse();
        assertThat(inventory.httpStatus()).isEqualTo(500);
        assertThat(inventory.error()).contains("500");
        assertThat(overview.sections().get("payments").available()).isTrue();
        server.verify();
    }

    private ReportingService newService(RestClient.Builder builder) {
        return new ReportingService(builder, TOKEN,
                "http://identity.test", "http://catalog.test", "http://inventory.test",
                "http://orders.test", "http://payments.test", "http://operations.test", "http://support.test");
    }

    private void expectOk(MockRestServiceServer server, String url, String json) {
        server.expect(once(), requestTo(url))
                .andExpect(method(HttpMethod.GET))
                .andExpect(header("X-Internal-Token", TOKEN))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));
    }
}
