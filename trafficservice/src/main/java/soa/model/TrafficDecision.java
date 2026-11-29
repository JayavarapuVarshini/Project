package soa.model;

/**
 * Result of a traffic check. allowed=false means the request must be rejected
 * with HTTP 429 (Too Many Requests).
 */
public record TrafficDecision(
        boolean allowed,
        String reason,
        String message,
        String customerId,
        String date,
        String dayOfWeek,
        DayType dayType,
        int limitPerMinute,
        int usedThisMinute,
        int remainingThisMinute,
        int limitPerDay,
        int usedToday,
        int remainingToday,
        int activeCustomersThisMinute,
        int maxActiveCustomersPerMinute,
        long retryAfterSeconds) {
}
