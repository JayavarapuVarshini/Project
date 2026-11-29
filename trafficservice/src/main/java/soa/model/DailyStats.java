package soa.model;

import java.util.HashSet;
import java.util.Set;

/**
 * Traffic statistics for one date (used by the report endpoint to show
 * on which days customers are more).
 */
public class DailyStats {

    private final String date;
    private final String dayOfWeek;
    private DayType dayType;
    private long totalRequests;
    private long allowedRequests;
    private long blockedRequests;
    private final Set<String> customers = new HashSet<>();

    public DailyStats(String date, String dayOfWeek, DayType dayType) {
        this.date = date;
        this.dayOfWeek = dayOfWeek;
        this.dayType = dayType;
    }

    public void record(String customerId, boolean allowed, DayType currentDayType) {
        this.dayType = currentDayType;
        totalRequests++;
        if (allowed) {
            allowedRequests++;
        } else {
            blockedRequests++;
        }
        customers.add(customerId);
    }

    public String getDate() {
        return date;
    }

    public String getDayOfWeek() {
        return dayOfWeek;
    }

    public DayType getDayType() {
        return dayType;
    }

    public long getTotalRequests() {
        return totalRequests;
    }

    public long getAllowedRequests() {
        return allowedRequests;
    }

    public long getBlockedRequests() {
        return blockedRequests;
    }

    public int getUniqueCustomers() {
        return customers.size();
    }
}
