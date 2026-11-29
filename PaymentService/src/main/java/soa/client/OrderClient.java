package soa.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import soa.exception.ServiceUnavailableException;

/**
 * Service-to-service call: PAYMENTSERVICE -> ORDERSERVICE (found through Eureka).
 * Reads the order before a payment and marks it PAID afterwards.
 */
@Component
public class OrderClient {

    private static final Logger log = LoggerFactory.getLogger(OrderClient.class);

    private final ObjectProvider<DiscoveryClient> discoveryClient;
    private final RestClient restClient;
    private final boolean enabled;
    private final String serviceId;

    public OrderClient(ObjectProvider<DiscoveryClient> discoveryClient,
                       @Value("${payments.order-check.enabled:true}") boolean enabled,
                       @Value("${payments.order-service-id:ORDERSERVICE}") String serviceId) {
        this.discoveryClient = discoveryClient;
        this.restClient = RestClient.create();
        this.enabled = enabled;
        this.serviceId = serviceId;
    }

    /** false only in tests (payments.order-check.enabled=false). */
    public boolean isEnabled() {
        return enabled;
    }

    private String baseUrl() {
        DiscoveryClient discovery = discoveryClient.getIfAvailable();
        List<ServiceInstance> instances = discovery == null ? null : discovery.getInstances(serviceId);
        if (instances == null || instances.isEmpty()) {
            throw new ServiceUnavailableException(serviceId + " is not available (not registered in Eureka)");
        }
        ServiceInstance instance = instances.get(ThreadLocalRandom.current().nextInt(instances.size()));
        return instance.getUri() + "/api/orders/";
    }

    /**
     * @return the order, or null if it does not exist (404)
     * @throws ServiceUnavailableException if the order service is not registered or not reachable
     */
    public OrderInfo getOrder(Long orderId) {
        String url = baseUrl() + orderId;
        try {
            Map<?, ?> body = restClient.get().uri(url).retrieve().body(Map.class);
            return toOrder(body);
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        } catch (ResourceAccessException e) {
            throw new ServiceUnavailableException(serviceId + " is not reachable: " + e.getMessage());
        }
    }

    /** Sets the order status to PAID. Returns false if that did not work (the payment itself is kept). */
    public boolean markPaid(Long orderId) {
        try {
            restClient.put()
                    .uri(baseUrl() + orderId + "/status")
                    .body(Map.of("status", "PAID"))
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (RestClientException | ServiceUnavailableException e) {
            log.warn("Could not mark order {} as PAID: {}", orderId, e.getMessage());
            return false;
        }
    }

    /** Converts {"code":200,"order":{...}} into an OrderInfo. */
    static OrderInfo toOrder(Map<?, ?> body) {
        if (body == null || !(body.get("order") instanceof Map<?, ?> order)) {
            return null;
        }
        Object status = order.get("status");
        return new OrderInfo(
                toLong(order.get("orderId")),
                toLong(order.get("userId")),
                order.get("totalAmount") instanceof Number total ? total.doubleValue() : null,
                status == null ? null : status.toString());
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
