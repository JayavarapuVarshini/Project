package soa.service;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import soa.model.DailyStats;
import soa.model.DayType;
import soa.model.TrafficDecision;
import soa.model.TrafficRule;

/**
 * Traffic control (rate limiting) logic.
 *
 * On a NORMAL day each customer gets the normal limits.
 * On a PEAK day (configured busy weekdays or special dates, when customers are more)
 * each customer gets stricter limits, and only a fixed number of different customers
 * are served per minute; extra customers are told to retry later (HTTP 429).
 *
 * Counting uses a fixed one-minute window and a per-day counter.
 * All state is in memory, and methods are synchronized so counts stay correct
 * when many requests arrive at the same time.
 */
public class TrafficControlService {

    public static final String REASON_OK = "OK";
    public static final String REASON_HIGH_TRAFFIC = "HIGH_TRAFFIC";
    public static final String REASON_MINUTE_LIMIT = "MINUTE_LIMIT_EXCEEDED";
    public static final String REASON_DAILY_LIMIT = "DAILY_LIMIT_EXCEEDED";

    private final Clock clock;

    private TrafficRule normalRule;
    private TrafficRule peakRule;
    private final Set<DayOfWeek> peakDays = EnumSet.noneOf(DayOfWeek.class);
    private final Set<LocalDate> specialDates = new TreeSet<>();

    /** When set, this day of week is used instead of the real one (for demo). */
    private DayOfWeek simulatedDay;

    // current one-minute window
    private long currentMinute = Long.MIN_VALUE;
    private final Map<String, Integer> minuteCounts = new HashMap<>();

    // current day
    private LocalDate currentDate;
    private final Map<String, Integer> dayCounts = new HashMap<>();

    // history per date (for the report)
    private final Map<LocalDate, DailyStats> history = new TreeMap<>();

    public TrafficControlService(Clock clock,
                                 TrafficRule normalRule,
                                 TrafficRule peakRule,
                                 Collection<DayOfWeek> peakDays,
                                 Collection<LocalDate> specialDates) {
        this.clock = clock;
        this.normalRule = normalRule;
        this.peakRule = peakRule;
        if (peakDays != null) {
            this.peakDays.addAll(peakDays);
        }
        if (specialDates != null) {
            this.specialDates.addAll(specialDates);
        }
    }

    // ===================================================================
    // Main check
    // ===================================================================

    public synchronized TrafficDecision check(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("customerId is required");
        }
        String customer = customerId.trim();

        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone());
        rollWindows(now, today);

        DayType dayType = dayTypeOf(today);
        TrafficRule rule = ruleFor(dayType);

        int usedMinute = minuteCounts.getOrDefault(customer, 0);
        int usedDay = dayCounts.getOrDefault(customer, 0);
        boolean activeThisMinute = minuteCounts.containsKey(customer);
        int activeCustomers = minuteCounts.size();

        String reason = REASON_OK;
        String message;
        long retryAfter = 0;

        if (!activeThisMinute && activeCustomers >= rule.maxActiveCustomersPerMinute()) {
            reason = REASON_HIGH_TRAFFIC;
            message = "Too many customers right now (" + dayType + " day). Please try again after "
                    + secondsToNextMinute(now) + " seconds.";
            retryAfter = secondsToNextMinute(now);
        } else if (usedMinute >= rule.perCustomerPerMinute()) {
            reason = REASON_MINUTE_LIMIT;
            message = "You can make only " + rule.perCustomerPerMinute() + " requests per minute on a "
                    + dayType + " day. Please wait " + secondsToNextMinute(now) + " seconds.";
            retryAfter = secondsToNextMinute(now);
        } else if (usedDay >= rule.perCustomerPerDay()) {
            reason = REASON_DAILY_LIMIT;
            message = "Daily limit of " + rule.perCustomerPerDay() + " requests reached for today ("
                    + dayType + " day). Please try again tomorrow.";
            retryAfter = secondsToMidnight(now);
        } else {
            usedMinute++;
            usedDay++;
            minuteCounts.put(customer, usedMinute);
            dayCounts.put(customer, usedDay);
            activeCustomers = minuteCounts.size();
            message = "Request allowed";
        }

        boolean allowed = REASON_OK.equals(reason);
        statsFor(today).record(customer, allowed, dayType);

        return new TrafficDecision(
                allowed,
                reason,
                message,
                customer,
                today.toString(),
                effectiveDayOfWeek(today).toString(),
                dayType,
                rule.perCustomerPerMinute(),
                usedMinute,
                Math.max(0, rule.perCustomerPerMinute() - usedMinute),
                rule.perCustomerPerDay(),
                usedDay,
                Math.max(0, rule.perCustomerPerDay() - usedDay),
                activeCustomers,
                rule.maxActiveCustomersPerMinute(),
                retryAfter);
    }

    // ===================================================================
    // Status / usage / report
    // ===================================================================

    public synchronized Map<String, Object> status() {
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone());
        rollWindows(now, today);

        DayType dayType = dayTypeOf(today);
        DailyStats stats = statsFor(today);

        Map<String, Object> status = new LinkedHashMap<>();
        status.put("date", today.toString());
        status.put("realDayOfWeek", today.getDayOfWeek().toString());
        status.put("effectiveDayOfWeek", effectiveDayOfWeek(today).toString());
        status.put("simulated", simulatedDay != null);
        status.put("dayType", dayType);
        status.put("specialDate", specialDates.contains(today));
        status.put("activeRule", ruleFor(dayType));
        status.put("activeCustomersThisMinute", minuteCounts.size());
        status.put("totalRequestsToday", stats.getTotalRequests());
        status.put("allowedRequestsToday", stats.getAllowedRequests());
        status.put("blockedRequestsToday", stats.getBlockedRequests());
        status.put("uniqueCustomersToday", stats.getUniqueCustomers());
        status.put("requestsPerCustomerToday", new TreeMap<>(dayCounts));
        return status;
    }

    public synchronized Map<String, Object> customerUsage(String customerId) {
        if (customerId == null || customerId.isBlank()) {
            throw new IllegalArgumentException("customerId is required");
        }
        String customer = customerId.trim();
        Instant now = clock.instant();
        LocalDate today = LocalDate.ofInstant(now, zone());
        rollWindows(now, today);

        DayType dayType = dayTypeOf(today);
        TrafficRule rule = ruleFor(dayType);
        int usedMinute = minuteCounts.getOrDefault(customer, 0);
        int usedDay = dayCounts.getOrDefault(customer, 0);

        Map<String, Object> usage = new LinkedHashMap<>();
        usage.put("customerId", customer);
        usage.put("date", today.toString());
        usage.put("dayType", dayType);
        usage.put("limitPerMinute", rule.perCustomerPerMinute());
        usage.put("usedThisMinute", usedMinute);
        usage.put("remainingThisMinute", Math.max(0, rule.perCustomerPerMinute() - usedMinute));
        usage.put("limitPerDay", rule.perCustomerPerDay());
        usage.put("usedToday", usedDay);
        usage.put("remainingToday", Math.max(0, rule.perCustomerPerDay() - usedDay));
        return usage;
    }

    public synchronized List<DailyStats> report() {
        return new ArrayList<>(history.values());
    }

    // ===================================================================
    // Rules management
    // ===================================================================

    public synchronized Map<String, Object> rules() {
        Map<String, Object> rules = new LinkedHashMap<>();
        rules.put("zone", zone().toString());
        rules.put("normal", normalRule);
        rules.put("peak", peakRule);
        rules.put("peakDays", new ArrayList<>(peakDays));
        List<String> dates = new ArrayList<>();
        for (LocalDate d : specialDates) {
            dates.add(d.toString());
        }
        rules.put("specialDates", dates);
        rules.put("simulatedDay", simulatedDay == null ? null : simulatedDay.toString());
        return rules;
    }

    public synchronized TrafficRule updateRule(DayType dayType, TrafficRule rule) {
        if (dayType == null) {
            throw new IllegalArgumentException("dayType must be NORMAL or PEAK");
        }
        validate(rule);
        if (dayType == DayType.PEAK) {
            peakRule = rule;
        } else {
            normalRule = rule;
        }
        return rule;
    }

    public synchronized List<DayOfWeek> setPeakDays(Collection<DayOfWeek> days) {
        if (days == null) {
            throw new IllegalArgumentException("days is required");
        }
        peakDays.clear();
        peakDays.addAll(days);
        return new ArrayList<>(peakDays);
    }

    public synchronized boolean addSpecialDate(LocalDate date) {
        if (date == null) {
            throw new IllegalArgumentException("date is required");
        }
        return specialDates.add(date);
    }

    public synchronized boolean removeSpecialDate(LocalDate date) {
        return specialDates.remove(date);
    }

    /** Pretend today is the given day of week (null = use the real day). */
    public synchronized void simulateDay(DayOfWeek day) {
        this.simulatedDay = day;
    }

    /** Clears all counters (rules stay the same). */
    public synchronized void reset() {
        minuteCounts.clear();
        dayCounts.clear();
        history.clear();
        currentMinute = Long.MIN_VALUE;
        currentDate = null;
    }

    // ===================================================================
    // Helpers
    // ===================================================================

    public synchronized DayType dayTypeOf(LocalDate date) {
        if (specialDates.contains(date)) {
            return DayType.PEAK;
        }
        return peakDays.contains(effectiveDayOfWeek(date)) ? DayType.PEAK : DayType.NORMAL;
    }

    private DayOfWeek effectiveDayOfWeek(LocalDate date) {
        return simulatedDay != null ? simulatedDay : date.getDayOfWeek();
    }

    private TrafficRule ruleFor(DayType dayType) {
        return dayType == DayType.PEAK ? peakRule : normalRule;
    }

    private ZoneId zone() {
        return clock.getZone();
    }

    private void rollWindows(Instant now, LocalDate today) {
        long minute = now.getEpochSecond() / 60;
        if (minute != currentMinute) {
            currentMinute = minute;
            minuteCounts.clear();
        }
        if (!today.equals(currentDate)) {
            currentDate = today;
            dayCounts.clear();
        }
    }

    private DailyStats statsFor(LocalDate date) {
        return history.computeIfAbsent(date,
                d -> new DailyStats(d.toString(), effectiveDayOfWeek(d).toString(), dayTypeOf(d)));
    }

    private long secondsToNextMinute(Instant now) {
        long seconds = 60 - (now.getEpochSecond() % 60);
        return seconds == 0 ? 60 : seconds;
    }

    private long secondsToMidnight(Instant now) {
        LocalDateTime local = LocalDateTime.ofInstant(now, zone());
        LocalDateTime midnight = local.toLocalDate().plusDays(1).atStartOfDay();
        return Math.max(1, Duration.between(local, midnight).getSeconds());
    }

    private void validate(TrafficRule rule) {
        if (rule == null) {
            throw new IllegalArgumentException("rule is required");
        }
        if (rule.perCustomerPerMinute() < 1 || rule.perCustomerPerDay() < 1
                || rule.maxActiveCustomersPerMinute() < 1) {
            throw new IllegalArgumentException("all limits must be at least 1");
        }
        if (rule.perCustomerPerMinute() > rule.perCustomerPerDay()) {
            throw new IllegalArgumentException("perCustomerPerMinute cannot be more than perCustomerPerDay");
        }
    }
}
