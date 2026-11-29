package soa.traffic;

import java.time.Duration;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Calls the traffic service (found through Eureka) to ask whether a customer's
 * request may go through.
 */
@Component
public class TrafficClient {

    private static final Logger log = LoggerFactory.getLogger(TrafficClient.class);

    private final DiscoveryClient discoveryClient;
    private final String serviceId;
    private final RestClient restClient;

    public TrafficClient(DiscoveryClient discoveryClient,
                         @Value("${traffic.service-id:TRAFFICSERVICE}") String serviceId,
                         @Value("${traffic.timeout-ms:2000}") long timeoutMs) {
        this.discoveryClient = discoveryClient;
        this.serviceId = serviceId;
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofMillis(timeoutMs));
        factory.setReadTimeout(Duration.ofMillis(timeoutMs));
        this.restClient = RestClient.builder().requestFactory(factory).build();
    }

    /**
     * @return the traffic decision, or null if the traffic service could not be reached
     */
    public TrafficResult check(String customerId, String path) {
        List<ServiceInstance> instances = discoveryClient.getInstances(serviceId);
        if (instances == null || instances.isEmpty()) {
            log.warn("Traffic service {} is not registered in Eureka", serviceId);
            return null;
        }
        String url = instances.get(0).getUri() + "/api/traffic/check";
        String json = "{\"customerId\":\"" + escape(customerId) + "\",\"path\":\"" + escape(path) + "\"}";
        try {
            ResponseEntity<String> response = restClient.post()
                    .uri(url)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(json)
                    .retrieve()
                    .toEntity(String.class);
            return new TrafficResult(response.getStatusCode().value(), response.getBody(), response.getHeaders());
        } catch (RestClientResponseException e) {
            // 429 Too Many Requests (or another error status) from the traffic service
            return new TrafficResult(e.getStatusCode().value(), e.getResponseBodyAsString(), e.getResponseHeaders());
        } catch (RestClientException e) {
            log.warn("Traffic service call failed: {}", e.getMessage());
            return null;
        }
    }

    private static String escape(String value) {
        return value == null ? "" : value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
