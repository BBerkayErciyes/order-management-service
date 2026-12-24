package com.berkay.ordermanagementservice;

import com.berkay.ordermanagementservice.dto.OrderRequest.Item;
import com.berkay.ordermanagementservice.exception.InsufficientStockException;
import com.berkay.ordermanagementservice.service.OrderService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.TestPropertySource;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Needs real ports, because actuator has its own. */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@TestPropertySource(properties = {"management.server.port=0", "management.prometheus.metrics.export.enabled=true"})
class MonitoringTest extends IntegrationTest
{
    @LocalServerPort
    private int apiPort;
    @LocalManagementPort
    private int managementPort;
    @Autowired
    private OrderService orderService;

    private HttpResponse<String> get(int port, String path) throws Exception
    {
        return HttpClient.newHttpClient().send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    private double metric(String name) throws Exception
    {
        return get(managementPort, "/actuator/prometheus").body().lines()
                .filter(line -> line.startsWith(name + " "))
                .mapToDouble(line -> Double.parseDouble(line.substring(line.lastIndexOf(' '))))
                .findFirst().orElseThrow(() -> new AssertionError("No metric " + name));
    }

    @Test
    void healthShowsNoDetails() throws Exception
    {
        for (String path : List.of("/actuator/health", "/actuator/health/liveness", "/actuator/health/readiness"))
        {
            var response = get(managementPort, path);
            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).contains("\"UP\"").doesNotContain("components");
        }
        assertThat(get(managementPort, "/actuator/env").statusCode()).isEqualTo(404);
    }

    @Test
    void theApiPortOnlyHasTheProbes() throws Exception
    {
        assertThat(get(apiPort, "/livez").statusCode()).isEqualTo(200);
        assertThat(get(apiPort, "/readyz").statusCode()).isEqualTo(200);
        assertThat(get(apiPort, "/actuator/prometheus").statusCode()).isEqualTo(404);
        assertThat(get(apiPort, "/actuator/health").statusCode()).isEqualTo(404);
    }

    @Test
    void countsOnlyWhatWasCommitted() throws Exception
    {
        createCustomer(USER, "ROLE_USER");
        long product = createProduct("Laptop", "10", 1);
        String newOrders = "orders_status_changes_total{to=\"NEW\"}";
        String paidOrders = "orders_status_changes_total{to=\"PAID\"}";
        double before = metric(newOrders);
        double paidBefore = metric(paidOrders);

        long id = orderService.placeOrder(USER, null, List.of(new Item(product, 1))).id();
        assertThatThrownBy(() -> orderService.placeOrder(USER, null, List.of(new Item(product, 1)))).isInstanceOf(InsufficientStockException.class);
        payOrder(id);
        payOrder(id);

        assertThat(metric(newOrders)).isEqualTo(before + 1);
        assertThat(metric(paidOrders)).isEqualTo(paidBefore + 1);
        assertThat(metric("payments_webhooks_total{result=\"DUPLICATE\"}")).isEqualTo(1);
    }

    @Test
    void exposesCacheAndLatencyMetrics() throws Exception
    {
        get(apiPort, "/livez");
        assertThat(get(managementPort, "/actuator/prometheus").body())
                .contains("cache_gets_total", "http_server_requests_seconds_bucket", "hikaricp_connections_active", "logins_total");
    }
}
