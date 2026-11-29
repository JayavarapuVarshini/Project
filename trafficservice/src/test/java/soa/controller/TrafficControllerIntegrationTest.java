package soa.controller;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

/**
 * Integration tests: the full Spring Boot application context is started and the
 * HTTP endpoints are called through MockMvc. The clock is fixed to a Tuesday
 * (normal day) so the results are always the same.
 * Test limits (src/test/resources): normal 3/minute, peak 2/minute.
 */
@SpringBootTest
class TrafficControllerIntegrationTest {

    @TestConfiguration
    static class FixedClockConfig {
        @Bean
        @Primary
        Clock fixedTestClock() {
            ZoneId zone = ZoneId.of("Asia/Kolkata");
            return Clock.fixed(LocalDateTime.of(2026, 11, 24, 10, 0, 5).atZone(zone).toInstant(), zone);
        }
    }

    @Autowired
    WebApplicationContext context;

    MockMvc mockMvc;

    @BeforeEach
    void setUp() throws Exception {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).build();
        mockMvc.perform(post("/api/traffic/reset")).andExpect(status().isOk());
        mockMvc.perform(delete("/api/traffic/simulate")).andExpect(status().isOk());
    }

    private String checkBody(String customer) {
        return "{\"customerId\":\"" + customer + "\",\"path\":\"/gateway/ORDERSERVICE/orders\"}";
    }

    @Test
    @DisplayName("Positive: POST /api/traffic/check returns 200 with rate limit headers")
    void checkAllowed() throws Exception {
        mockMvc.perform(post("/api/traffic/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkBody("ravi")))
                .andExpect(status().isOk())
                .andExpect(header().string("X-RateLimit-Limit", "3"))
                .andExpect(header().string("X-RateLimit-Remaining", "2"))
                .andExpect(header().string("X-Traffic-Day-Type", "NORMAL"))
                .andExpect(jsonPath("$.code").value(200))
                .andExpect(jsonPath("$.decision.allowed").value(true))
                .andExpect(jsonPath("$.decision.dayType").value("NORMAL"));
    }

    @Test
    @DisplayName("Negative: 4th request in a minute on a normal day returns 429 Too Many Requests")
    void checkBlockedAfterLimit() throws Exception {
        for (int i = 0; i < 3; i++) {
            mockMvc.perform(post("/api/traffic/check")
                            .contentType(MediaType.APPLICATION_JSON)
                            .content(checkBody("ravi")))
                    .andExpect(status().isOk());
        }
        mockMvc.perform(post("/api/traffic/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(checkBody("ravi")))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.code").value(429))
                .andExpect(jsonPath("$.decision.allowed").value(false))
                .andExpect(jsonPath("$.decision.reason").value("MINUTE_LIMIT_EXCEEDED"));
    }

    @Test
    @DisplayName("Peak day (simulated Saturday) blocks after only 2 requests")
    void peakDayStricter() throws Exception {
        mockMvc.perform(post("/api/traffic/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"day\":\"SATURDAY\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulatedDay").value("SATURDAY"));

        mockMvc.perform(get("/api/traffic/try/kiran")).andExpect(status().isOk());
        mockMvc.perform(get("/api/traffic/try/kiran")).andExpect(status().isOk());
        mockMvc.perform(get("/api/traffic/try/kiran"))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.decision.dayType").value("PEAK"));

        mockMvc.perform(get("/api/traffic/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.dayType").value("PEAK"))
                .andExpect(jsonPath("$.blockedRequestsToday").value(1));
    }

    @Test
    @DisplayName("Negative: missing customerId returns 400 with field error")
    void validationError() throws Exception {
        mockMvc.perform(post("/api/traffic/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"path\":\"/x\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400))
                .andExpect(jsonPath("$.fields.customerId").value("customerId is required"));
    }

    @Test
    @DisplayName("Negative: malformed JSON returns 400")
    void malformedJson() throws Exception {
        mockMvc.perform(post("/api/traffic/check")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{not json"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(400));
    }

    @Test
    @DisplayName("Rules: update valid rule, reject invalid rule and invalid day type")
    void updateRules() throws Exception {
        mockMvc.perform(put("/api/traffic/rules/NORMAL")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"perCustomerPerMinute\":3,\"perCustomerPerDay\":100,\"maxActiveCustomersPerMinute\":100}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.rule.perCustomerPerMinute").value(3));

        mockMvc.perform(put("/api/traffic/rules/PEAK")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"perCustomerPerMinute\":0,\"perCustomerPerDay\":50,\"maxActiveCustomersPerMinute\":20}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fields.perCustomerPerMinute").exists());

        mockMvc.perform(put("/api/traffic/rules/HOLIDAY")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"perCustomerPerMinute\":1,\"perCustomerPerDay\":50,\"maxActiveCustomersPerMinute\":20}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("dayType must be NORMAL or PEAK"));
    }

    @Test
    @DisplayName("Special dates: add, list, delete, delete missing -> 404, invalid date -> 400")
    void specialDates() throws Exception {
        mockMvc.perform(post("/api/traffic/special-dates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"2026-12-25\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/traffic/rules"))
                .andExpect(jsonPath("$.specialDates[0]").value("2026-12-25"));
        mockMvc.perform(delete("/api/traffic/special-dates/2026-12-25"))
                .andExpect(status().isOk());
        mockMvc.perform(delete("/api/traffic/special-dates/2026-12-25"))
                .andExpect(status().isNotFound());
        mockMvc.perform(post("/api/traffic/special-dates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"date\":\"25-12-2026\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("Contract: the decision JSON always has the fields the gateway and clients rely on")
    void decisionContract() throws Exception {
        mockMvc.perform(get("/api/traffic/try/contract-user"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").isNumber())
                .andExpect(jsonPath("$.decision.allowed").isBoolean())
                .andExpect(jsonPath("$.decision.reason").isString())
                .andExpect(jsonPath("$.decision.message").isString())
                .andExpect(jsonPath("$.decision.customerId").value("contract-user"))
                .andExpect(jsonPath("$.decision.date").value("2026-11-24"))
                .andExpect(jsonPath("$.decision.dayOfWeek").value("TUESDAY"))
                .andExpect(jsonPath("$.decision.dayType").isString())
                .andExpect(jsonPath("$.decision.limitPerMinute").isNumber())
                .andExpect(jsonPath("$.decision.remainingThisMinute").isNumber())
                .andExpect(jsonPath("$.decision.limitPerDay").isNumber())
                .andExpect(jsonPath("$.decision.remainingToday").isNumber())
                .andExpect(jsonPath("$.decision.retryAfterSeconds").isNumber());
    }

    @Test
    @DisplayName("Customer usage and report endpoints")
    void customerAndReport() throws Exception {
        mockMvc.perform(get("/api/traffic/try/meena")).andExpect(status().isOk());
        mockMvc.perform(get("/api/traffic/customers/meena"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.usedToday").value(1))
                .andExpect(jsonPath("$.remainingThisMinute").value(2));
        mockMvc.perform(get("/api/traffic/report"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.days[0].date").value("2026-11-24"))
                .andExpect(jsonPath("$.days[0].uniqueCustomers").value(1));
    }

    @Test
    @DisplayName("Negative: invalid simulate day returns 400")
    void invalidSimulateDay() throws Exception {
        mockMvc.perform(post("/api/traffic/simulate")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"day\":\"FUNDAY\"}"))
                .andExpect(status().isBadRequest());
    }
}
