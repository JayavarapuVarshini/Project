package soa.model;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Body for POST /api/traffic/check
 * { "customerId": "ravi", "path": "/gateway/ORDERSERVICE/orders" }
 */
public record TrafficCheckRequest(
        @NotBlank(message = "customerId is required")
        @Size(max = 100, message = "customerId must be at most 100 characters")
        String customerId,

        String path) {
}
