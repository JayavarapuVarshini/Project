package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.model.DailyStats;
import soa.model.DayType;
import soa.model.TrafficDecision;
import soa.model.TrafficRule;

/**
 * Unit tests for the traffic control logic (JUnit 5 + AssertJ).
 * 2026-11-24 is a TUESDAY (normal day), 2026-11-28 is a SATURDAY (peak day).
 */
class TrafficControlServiceTest {

    private static final ZoneId ZONE = ZoneId.of("Asia/Kolkata");
    private static final LocalDateTime TUESDAY_10AM = LocalDateTime.of(2026, 11, 24, 10, 0, 5);
    private static final LocalDateTime SATURDAY_10AM = LocalDateTime.of(2026, 11, 28, 10, 0, 5);

    private MutableClock clock;
    private TrafficControlService service;

    private TrafficControlService serviceAt(LocalDateTime time) {
        clock = new MutableClock(time.atZone(ZONE).toInstant(), ZONE);
        return new TrafficControlService(
                clock,
                new TrafficRule(3, 10, 5),   // normal day
                new TrafficRule(2, 4, 2),    // peak day
                Set.of(DayOfWeek.FRIDAY, DayOfWeek.SATURDAY, DayOfWeek.SUNDAY),
                Set.of(LocalDate.of(2026, 12, 25)));
    }

    @BeforeEach
    void setUp() {
        service = serviceAt(TUESDAY_10AM);
    }

    @Test
    @DisplayName("Positive: requests within the normal-day limit are allowed")
    void allowsRequestsWithinNormalLimit() {
        TrafficDecision first = service.check("ravi");
        TrafficDecision second = service.check("ravi");

        assertThat(first.allowed()).isTrue();
        assertThat(first.dayType()).isEqualTo(DayType.NORMAL);
        assertThat(first.reason()).isEqualTo(TrafficControlService.REASON_OK);
        assertThat(second.usedThisMinute()).isEqualTo(2);
        assertThat(second.remainingThisMinute()).isEqualTo(1);
        assertThat(second.dayOfWeek()).isEqualTo("TUESDAY");
    }

    @Test
    @DisplayName("Negative: customer is blocked after the per-minute limit on a normal day")
    void blocksAfterMinuteLimitOnNormalDay() {
        service.check("ravi");
        service.check("ravi");
        service.check("ravi");

        TrafficDecision blocked = service.check("ravi");

        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.reason()).isEqualTo(TrafficControlService.REASON_MINUTE_LIMIT);
        assertThat(blocked.retryAfterSeconds()).isBetween(1L, 60L);
        assertThat(blocked.remainingThisMinute()).isZero();
    }

    @Test
    @DisplayName("Peak day (Saturday) uses the stricter limit")
    void peakDayUsesStricterLimit() {
        service = serviceAt(SATURDAY_10AM);

        assertThat(service.check("ravi").allowed()).isTrue();
        assertThat(service.check("ravi").allowed()).isTrue();
        TrafficDecision third = service.check("ravi");

        assertThat(third.allowed()).isFalse();
        assertThat(third.dayType()).isEqualTo(DayType.PEAK);
        assertThat(third.limitPerMinute()).isEqualTo(2);
    }

    @Test
    @DisplayName("A special date (festival) is a peak day even on a weekday")
    void specialDateIsPeak() {
        // 2026-12-25 is a Friday, but test with a date not in peak days too
        assertThat(service.dayTypeOf(LocalDate.of(2026, 12, 25))).isEqualTo(DayType.PEAK);
        service.addSpecialDate(LocalDate.of(2026, 11, 24));
        assertThat(service.dayTypeOf(LocalDate.of(2026, 11, 24))).isEqualTo(DayType.PEAK);
        assertThat(service.check("ravi").dayType()).isEqualTo(DayType.PEAK);
    }

    @Test
    @DisplayName("Peak day: new customers are asked to wait when too many customers are active")
    void blocksNewCustomersWhenTooManyActiveOnPeakDay() {
        service = serviceAt(SATURDAY_10AM);

        assertThat(service.check("c1").allowed()).isTrue();
        assertThat(service.check("c2").allowed()).isTrue();

        TrafficDecision third = service.check("c3");
        assertThat(third.allowed()).isFalse();
        assertThat(third.reason()).isEqualTo(TrafficControlService.REASON_HIGH_TRAFFIC);

        // an already active customer can still continue
        assertThat(service.check("c1").allowed()).isTrue();
    }

    @Test
    @DisplayName("The minute counter resets when the next minute starts")
    void minuteWindowResets() {
        service.check("ravi");
        service.check("ravi");
        service.check("ravi");
        assertThat(service.check("ravi").allowed()).isFalse();

        clock.advance(Duration.ofSeconds(60));

        assertThat(service.check("ravi").allowed()).isTrue();
    }

    @Test
    @DisplayName("Negative: daily limit is enforced across minutes")
    void dailyLimitEnforced() {
        service = serviceAt(SATURDAY_10AM); // peak: 2 per minute, 4 per day
        service.check("ravi");
        service.check("ravi");
        clock.advance(Duration.ofMinutes(1));
        service.check("ravi");
        service.check("ravi");
        clock.advance(Duration.ofMinutes(1));

        TrafficDecision blocked = service.check("ravi");

        assertThat(blocked.allowed()).isFalse();
        assertThat(blocked.reason()).isEqualTo(TrafficControlService.REASON_DAILY_LIMIT);
        assertThat(blocked.usedToday()).isEqualTo(4);
    }

    @Test
    @DisplayName("The day counter resets on the next day")
    void dayWindowResets() {
        service = serviceAt(SATURDAY_10AM);
        for (int minute = 0; minute < 2; minute++) {
            service.check("ravi");
            service.check("ravi");
            clock.advance(Duration.ofMinutes(1));
        }
        assertThat(service.check("ravi").allowed()).isFalse();

        clock.advance(Duration.ofDays(1)); // Sunday, still peak, but new day
        assertThat(service.check("ravi").allowed()).isTrue();
    }

    @Test
    @DisplayName("Simulating a peak weekday switches the rules (used for the demo)")
    void simulateDay() {
        service.simulateDay(DayOfWeek.SATURDAY);
        assertThat(service.check("ravi").dayType()).isEqualTo(DayType.PEAK);
        assertThat(service.status()).containsEntry("simulated", true)
                                    .containsEntry("effectiveDayOfWeek", "SATURDAY");

        service.simulateDay(null);
        assertThat(service.status()).containsEntry("dayType", DayType.NORMAL);
    }

    @Test
    @DisplayName("Different customers have separate counters")
    void customersAreIndependent() {
        service.check("a");
        service.check("a");
        service.check("a");
        assertThat(service.check("a").allowed()).isFalse();
        assertThat(service.check("b").allowed()).isTrue();
    }

    @Test
    @DisplayName("Status and report show requests, blocked requests and unique customers per day")
    void statusAndReport() {
        service.check("a");
        service.check("b");
        service.check("a");
        service.check("a");
        service.check("a"); // blocked

        Map<String, Object> status = service.status();
        assertThat(status).containsEntry("totalRequestsToday", 5L)
                          .containsEntry("blockedRequestsToday", 1L)
                          .containsEntry("uniqueCustomersToday", 2);

        List<DailyStats> report = service.report();
        assertThat(report).hasSize(1);
        assertThat(report.get(0).getDate()).isEqualTo("2026-11-24");
        assertThat(report.get(0).getDayType()).isEqualTo(DayType.NORMAL);
    }

    @Test
    @DisplayName("Rules can be updated; invalid rules are rejected")
    void updateRules() {
        service.updateRule(DayType.NORMAL, new TrafficRule(1, 5, 5));
        service.check("ravi");
        assertThat(service.check("ravi").allowed()).isFalse();

        assertThatThrownBy(() -> service.updateRule(DayType.PEAK, new TrafficRule(0, 5, 5)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.updateRule(DayType.PEAK, new TrafficRule(10, 5, 5)))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("cannot be more");
        assertThatThrownBy(() -> service.updateRule(null, new TrafficRule(1, 5, 5)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("Negative: blank customer id is rejected")
    void blankCustomerRejected() {
        assertThatThrownBy(() -> service.check(" "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("customerId is required");
    }

    @Test
    @DisplayName("Reset clears all counters")
    void resetClearsCounters() {
        service.check("ravi");
        service.check("ravi");
        service.check("ravi");
        service.reset();
        assertThat(service.check("ravi").allowed()).isTrue();
        assertThat(service.customerUsage("ravi")).containsEntry("usedToday", 1);
    }
}
