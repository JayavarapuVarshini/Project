package soa.client;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.cloud.client.ServiceInstance;
import org.springframework.cloud.client.discovery.DiscoveryClient;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import soa.exception.ServiceUnavailableException;

/**
 * Service-to-service call: ORDERSERVICE -> RESTAURANTSERVICE.
 * The restaurant service is found through Eureka (DiscoveryClient), so no fixed URL is needed.
 * Used to read the real price / availability of a menu item when an order is placed.
 */
@Component
public class RestaurantClient {

    private final ObjectProvider<DiscoveryClient> discoveryClient;
    private final RestClient restClient;
    private final boolean enabled;
    private final String serviceId;

    public RestaurantClient(ObjectProvider<DiscoveryClient> discoveryClient,
                            @Value("${orders.restaurant-check.enabled:true}") boolean enabled,
                            @Value("${orders.restaurant-service-id:RESTAURANTSERVICE}") String serviceId) {
        this.discoveryClient = discoveryClient;
        this.restClient = RestClient.create();
        this.enabled = enabled;
        this.serviceId = serviceId;
    }

    /** false only in tests (orders.restaurant-check.enabled=false). */
    public boolean isEnabled() {
        return enabled;
    }

    /**
     * Reads one menu item from the restaurant service.
     * @return the menu item, or null if it does not exist (404)
     * @throws ServiceUnavailableException if the restaurant service is not registered or not reachable
     */
    public MenuItemInfo getMenuItem(Long itemId) {
        DiscoveryClient discovery = discoveryClient.getIfAvailable();
        List<ServiceInstance> instances = discovery == null ? null : discovery.getInstances(serviceId);
        if (instances == null || instances.isEmpty()) {
            throw new ServiceUnavailableException(serviceId + " is not available (not registered in Eureka)");
        }
        // simple load balancing between the instances
        ServiceInstance instance = instances.get(ThreadLocalRandom.current().nextInt(instances.size()));
        String url = instance.getUri() + "/api/menuitems/" + itemId;
        try {
            Map<?, ?> body = restClient.get().uri(url).retrieve().body(Map.class);
            return toMenuItem(body);
        } catch (HttpClientErrorException.NotFound e) {
            return null;
        } catch (ResourceAccessException e) {
            throw new ServiceUnavailableException(serviceId + " is not reachable: " + e.getMessage());
        }
    }

    /** Converts {"code":200,"menuItem":{...}} into a MenuItemInfo. */
    static MenuItemInfo toMenuItem(Map<?, ?> body) {
        if (body == null || !(body.get("menuItem") instanceof Map<?, ?> item)) {
            return null;
        }
        Object name = item.get("name");
        return new MenuItemInfo(
                toLong(item.get("id")),
                name == null ? null : name.toString(),
                item.get("price") instanceof Number price ? price.doubleValue() : 0.0,
                toLong(item.get("restaurantId")),
                Boolean.TRUE.equals(item.get("available")));
    }

    private static Long toLong(Object value) {
        return value instanceof Number number ? number.longValue() : null;
    }
}
