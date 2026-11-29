package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.hamcrest.Matchers.containsString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.io.IOException;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.client.DefaultServiceInstance;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import soa.exception.ServiceNotFoundException;
import soa.exception.ServiceUnavailableException;

/**
 * Tests service discovery, round-robin load balancing, failover and error handling of the gateway.
 * Eureka is replaced by a mocked DiscoveryClient and the microservices by MockRestServiceServer.
 */
class GatewayServiceTest {

    private DiscoveryClient discoveryClient;
    private MockRestServiceServer server;
    private GatewayService gatewayService;

    private static ServiceInstance instance(String service, int port) {
        return new DefaultServiceInstance(service + "-" + port, service, "localhost", port, false);
    }

    @BeforeEach
    void setUp() {
        discoveryClient = mock(DiscoveryClient.class);
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        gatewayService = new GatewayService(discoveryClient, builder.build());
    }

    @Test
    @DisplayName("Positive: request is routed to the instance found in Eureka")
    void routesToDiscoveredInstance() {
        when(discoveryClient.getInstances("ORDERSERVICE")).thenReturn(List.of(instance("ORDERSERVICE", 8002)));
        server.expect(requestTo("http://localhost:8002/api/orders"))
              .andExpect(method(HttpMethod.GET))
              .andRespond(withSuccess("{\"code\":200,\"orders\":[]}", MediaType.APPLICATION_JSON));

        Object result = gatewayService.invokeService(HttpMethod.GET, "ORDERSERVICE", "orders", null);

        assertThat(result).isEqualTo("{\"code\":200,\"orders\":[]}");
        server.verify();
    }

    @Test
    @DisplayName("Positive: POST body is forwarded as JSON")
    void forwardsPostBody() {
        when(discoveryClient.getInstances("PAYMENTSERVICE")).thenReturn(List.of(instance("PAYMENTSERVICE", 8005)));
        server.expect(requestTo("http://localhost:8005/api/payments"))
              .andExpect(method(HttpMethod.POST))
              .andExpect(content().string(containsString("\"orderId\":1")))
              .andExpect(content().string(containsString("\"amount\":250")))
              .andRespond(withSuccess("{\"code\":200}", MediaType.APPLICATION_JSON));

        Object result = gatewayService.invokeService(HttpMethod.POST, "PAYMENTSERVICE", "payments",
                Map.of("orderId", 1, "amount", 250));

        assertThat(result).asString().contains("200");
        server.verify();
    }

    @Test
    @DisplayName("Positive: POST without body works (e.g. traffic reset)")
    void postWithoutBody() {
        when(discoveryClient.getInstances("TRAFFICSERVICE")).thenReturn(List.of(instance("TRAFFICSERVICE", 8006)));
        server.expect(requestTo("http://localhost:8006/api/traffic/reset"))
              .andExpect(method(HttpMethod.POST))
              .andRespond(withSuccess("{\"code\":200}", MediaType.APPLICATION_JSON));

        assertThat(gatewayService.invokeService(HttpMethod.POST, "TRAFFICSERVICE", "traffic/reset", null))
                .isEqualTo("{\"code\":200}");
    }

    @Test
    @DisplayName("Load balancing: requests are shared between instances (round-robin)")
    void roundRobinLoadBalancing() {
        when(discoveryClient.getInstances("RESTAURANTSERVICE"))
                .thenReturn(List.of(instance("RESTAURANTSERVICE", 8001), instance("RESTAURANTSERVICE", 8011)));
        server.expect(requestTo("http://localhost:8001/api/restaurants")).andRespond(withSuccess("A", MediaType.TEXT_PLAIN));
        server.expect(requestTo("http://localhost:8011/api/restaurants")).andRespond(withSuccess("B", MediaType.TEXT_PLAIN));
        server.expect(requestTo("http://localhost:8001/api/restaurants")).andRespond(withSuccess("A", MediaType.TEXT_PLAIN));

        assertThat(gatewayService.invokeService(HttpMethod.GET, "RESTAURANTSERVICE", "restaurants", null)).isEqualTo("A");
        assertThat(gatewayService.invokeService(HttpMethod.GET, "RESTAURANTSERVICE", "restaurants", null)).isEqualTo("B");
        assertThat(gatewayService.invokeService(HttpMethod.GET, "RESTAURANTSERVICE", "restaurants", null)).isEqualTo("A");
        server.verify();
    }

    @Test
    @DisplayName("Failover: if one instance is down the next instance is used")
    void failoverToNextInstance() {
        when(discoveryClient.getInstances("ORDERSERVICE"))
                .thenReturn(List.of(instance("ORDERSERVICE", 8002), instance("ORDERSERVICE", 8012)));
        server.expect(requestTo("http://localhost:8002/api/orders"))
              .andRespond(request -> { throw new IOException("Connection refused"); });
        server.expect(requestTo("http://localhost:8012/api/orders"))
              .andRespond(withSuccess("{\"code\":200}", MediaType.APPLICATION_JSON));

        assertThat(gatewayService.invokeService(HttpMethod.GET, "ORDERSERVICE", "orders", null))
                .isEqualTo("{\"code\":200}");
        server.verify();
    }

    @Test
    @DisplayName("Negative: service not registered in Eureka -> ServiceNotFoundException")
    void serviceNotFound() {
        when(discoveryClient.getInstances("UNKNOWN")).thenReturn(List.of());

        assertThatThrownBy(() -> gatewayService.invokeService(HttpMethod.GET, "UNKNOWN", "x", null))
                .isInstanceOf(ServiceNotFoundException.class)
                .hasMessageContaining("UNKNOWN");
    }

    @Test
    @DisplayName("Negative: all instances down -> ServiceUnavailableException")
    void allInstancesDown() {
        when(discoveryClient.getInstances("ORDERSERVICE")).thenReturn(List.of(instance("ORDERSERVICE", 8002)));
        server.expect(requestTo("http://localhost:8002/api/orders"))
              .andRespond(request -> { throw new IOException("Connection refused"); });

        assertThatThrownBy(() -> gatewayService.invokeService(HttpMethod.GET, "ORDERSERVICE", "orders", null))
                .isInstanceOf(ServiceUnavailableException.class);
    }

    @Test
    @DisplayName("Negative: error status from the microservice is passed on (not hidden)")
    void downstreamErrorPropagates() {
        when(discoveryClient.getInstances("RESTAURANTSERVICE")).thenReturn(List.of(instance("RESTAURANTSERVICE", 8001)));
        server.expect(requestTo("http://localhost:8001/api/restaurants/99"))
              .andRespond(withStatus(HttpStatus.NOT_FOUND).body("{\"code\":404}").contentType(MediaType.APPLICATION_JSON));

        RestClientResponseException error = null;
        try {
            gatewayService.invokeService(HttpMethod.DELETE, "RESTAURANTSERVICE", "restaurants/99", null);
        } catch (RestClientResponseException e) {
            error = e;
        }
        assertThat(error).isNotNull();
        assertThat(error.getStatusCode().value()).isEqualTo(404);
        assertThat(error.getResponseBodyAsString()).contains("404");
    }
}
