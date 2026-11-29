package soa.config;

import java.time.Clock;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashSet;
import java.util.Set;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import soa.model.TrafficRule;
import soa.service.TrafficControlService;

/**
 * Reads the traffic limits from application.properties and creates the
 * TrafficControlService with them.
 */
@Configuration
public class TrafficConfig {

    @Bean
    public Clock trafficClock(@Value("${traffic.zone:Asia/Kolkata}") String zone) {
        return Clock.system(ZoneId.of(zone));
    }

    @Bean
    public TrafficControlService trafficControlService(
            Clock trafficClock,
            @Value("${traffic.peak-days:FRIDAY,SATURDAY,SUNDAY}") String peakDays,
            @Value("${traffic.special-dates:}") String specialDates,
            @Value("${traffic.normal.per-customer-per-minute:10}") int normalPerMinute,
            @Value("${traffic.normal.per-customer-per-day:200}") int normalPerDay,
            @Value("${traffic.normal.max-active-customers-per-minute:100}") int normalActive,
            @Value("${traffic.peak.per-customer-per-minute:5}") int peakPerMinute,
            @Value("${traffic.peak.per-customer-per-day:50}") int peakPerDay,
            @Value("${traffic.peak.max-active-customers-per-minute:20}") int peakActive) {

        Set<DayOfWeek> days = new LinkedHashSet<>();
        for (String d : peakDays.split(",")) {
            if (d != null && !d.isBlank()) {
                days.add(DayOfWeek.valueOf(d.trim().toUpperCase()));
            }
        }

        Set<LocalDate> dates = new LinkedHashSet<>();
        for (String d : specialDates.split(",")) {
            if (d != null && !d.isBlank()) {
                dates.add(LocalDate.parse(d.trim()));
            }
        }

        return new TrafficControlService(
                trafficClock,
                new TrafficRule(normalPerMinute, normalPerDay, normalActive),
                new TrafficRule(peakPerMinute, peakPerDay, peakActive),
                days,
                dates);
    }
}
