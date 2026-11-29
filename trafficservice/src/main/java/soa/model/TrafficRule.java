package soa.model;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * Limits applied for one type of day (NORMAL or PEAK).
 *
 * perCustomerPerMinute       - how many requests one customer can make in one minute
 * perCustomerPerDay          - how many requests one customer can make in one day
 * maxActiveCustomersPerMinute- how many different customers are served in one minute;
 *                              extra (new) customers are asked to wait (high traffic)
 */
public record TrafficRule(
        @Min(value = 1, message = "perCustomerPerMinute must be at least 1")
        @Max(value = 100000, message = "perCustomerPerMinute is too large")
        int perCustomerPerMinute,

        @Min(value = 1, message = "perCustomerPerDay must be at least 1")
        @Max(value = 10000000, message = "perCustomerPerDay is too large")
        int perCustomerPerDay,

        @Min(value = 1, message = "maxActiveCustomersPerMinute must be at least 1")
        @Max(value = 10000000, message = "maxActiveCustomersPerMinute is too large")
        int maxActiveCustomersPerMinute) {
}
