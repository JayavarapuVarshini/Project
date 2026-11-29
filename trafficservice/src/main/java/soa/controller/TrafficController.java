package soa.controller;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import soa.model.DayType;
import soa.model.TrafficCheckRequest;
import soa.model.TrafficDecision;
import soa.model.TrafficRule;
import soa.service.TrafficControlService;

/**
 * Traffic control endpoints.
 *
 * POST   /api/traffic/check                 -> check (and count) one request for a customer
 * GET    /api/traffic/try/{customerId}      -> same as check, easy to try from a browser
 * GET    /api/traffic/status                -> today's traffic (day type, counts, active rule)
 * GET    /api/traffic/customers/{id}        -> usage of one customer
 * GET    /api/traffic/report                -> traffic per day (shows on which days customers are more)
 * GET    /api/traffic/rules                 -> configured limits, peak days, special dates
 * PUT    /api/traffic/rules/{NORMAL|PEAK}   -> change limits
 * PUT    /api/traffic/peak-days             -> change busy weekdays
 * POST   /api/traffic/special-dates         -> add a festival / sale date
 * DELETE /api/traffic/special-dates/{date}  -> remove a special date
 * POST   /api/traffic/simulate              -> pretend today is another weekday (demo)
 * DELETE /api/traffic/simulate              -> stop simulating
 * POST   /api/traffic/reset                 -> clear counters
 */
@RestController
@RequestMapping("api/traffic")
public class TrafficController {

    TrafficControlService TS;

    public TrafficController(TrafficControlService TS) {
        this.TS = TS;
    }

    @PostMapping("check")
    public ResponseEntity<Map<String, Object>> check(@Valid @RequestBody TrafficCheckRequest request) {
        return toResponse(TS.check(request.customerId()));
    }

    @GetMapping("try/{customerId}")
    public ResponseEntity<Map<String, Object>> tryRequest(@PathVariable String customerId) {
        return toResponse(TS.check(customerId));
    }

    @GetMapping("status")
    public Map<String, Object> status() {
        Map<String, Object> response = ok();
        response.putAll(TS.status());
        return response;
    }

    @GetMapping("customers/{customerId}")
    public Map<String, Object> customer(@PathVariable String customerId) {
        Map<String, Object> response = ok();
        response.putAll(TS.customerUsage(customerId));
        return response;
    }

    @GetMapping("report")
    public Map<String, Object> report() {
        Map<String, Object> response = ok();
        response.put("days", TS.report());
        return response;
    }

    @GetMapping("rules")
    public Map<String, Object> rules() {
        Map<String, Object> response = ok();
        response.putAll(TS.rules());
        return response;
    }

    @PutMapping("rules/{dayType}")
    public Map<String, Object> updateRule(@PathVariable String dayType, @Valid @RequestBody TrafficRule rule) {
        DayType type = parseDayType(dayType);
        Map<String, Object> response = ok();
        response.put("message", type + " day limits updated");
        response.put("dayType", type);
        response.put("rule", TS.updateRule(type, rule));
        return response;
    }

    @PutMapping("peak-days")
    public Map<String, Object> updatePeakDays(@RequestBody Map<String, List<String>> body) {
        List<String> names = body == null ? null : body.get("days");
        if (names == null) {
            throw new IllegalArgumentException("Body must be like {\"days\":[\"SATURDAY\",\"SUNDAY\"]}");
        }
        List<DayOfWeek> days = new ArrayList<>();
        for (String name : names) {
            days.add(parseDay(name));
        }
        Map<String, Object> response = ok();
        response.put("message", "Peak days updated");
        response.put("peakDays", TS.setPeakDays(days));
        return response;
    }

    @PostMapping("special-dates")
    public Map<String, Object> addSpecialDate(@RequestBody Map<String, String> body) {
        LocalDate date = parseDate(body == null ? null : body.get("date"));
        boolean added = TS.addSpecialDate(date);
        Map<String, Object> response = ok();
        response.put("message", added ? "Special date added" : "Special date already exists");
        response.put("date", date.toString());
        return response;
    }

    @DeleteMapping("special-dates/{date}")
    public ResponseEntity<Map<String, Object>> removeSpecialDate(@PathVariable String date) {
        LocalDate d = parseDate(date);
        Map<String, Object> response = new LinkedHashMap<>();
        if (TS.removeSpecialDate(d)) {
            response.put("code", 200);
            response.put("message", "Special date removed");
            response.put("date", d.toString());
            return ResponseEntity.ok(response);
        }
        response.put("code", 404);
        response.put("message", "Special date not found");
        response.put("date", d.toString());
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(response);
    }

    @PostMapping("simulate")
    public Map<String, Object> simulate(@RequestBody Map<String, String> body) {
        DayOfWeek day = parseDay(body == null ? null : body.get("day"));
        TS.simulateDay(day);
        Map<String, Object> response = ok();
        response.put("message", "Simulating " + day + " (dayType=" + TS.status().get("dayType") + ")");
        response.put("simulatedDay", day.toString());
        return response;
    }

    @DeleteMapping("simulate")
    public Map<String, Object> stopSimulation() {
        TS.simulateDay(null);
        Map<String, Object> response = ok();
        response.put("message", "Simulation stopped, using the real day");
        return response;
    }

    @PostMapping("reset")
    public Map<String, Object> reset() {
        TS.reset();
        Map<String, Object> response = ok();
        response.put("message", "Traffic counters cleared");
        return response;
    }

    // ---------------------------------------------------------------

    private ResponseEntity<Map<String, Object>> toResponse(TrafficDecision decision) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("code", decision.allowed() ? 200 : 429);
        body.put("decision", decision);

        ResponseEntity.BodyBuilder builder = ResponseEntity
                .status(decision.allowed() ? HttpStatus.OK : HttpStatus.TOO_MANY_REQUESTS)
                .header("X-RateLimit-Limit", String.valueOf(decision.limitPerMinute()))
                .header("X-RateLimit-Remaining", String.valueOf(decision.remainingThisMinute()))
                .header("X-Traffic-Day-Type", decision.dayType().toString());
        if (!decision.allowed()) {
            builder.header("Retry-After", String.valueOf(decision.retryAfterSeconds()));
        }
        return builder.body(body);
    }

    private Map<String, Object> ok() {
        Map<String, Object> response = new LinkedHashMap<>();
        response.put("code", 200);
        return response;
    }

    private DayType parseDayType(String value) {
        try {
            return DayType.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("dayType must be NORMAL or PEAK");
        }
    }

    private DayOfWeek parseDay(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("day is required, e.g. SATURDAY");
        }
        try {
            return DayOfWeek.valueOf(value.trim().toUpperCase());
        } catch (RuntimeException e) {
            throw new IllegalArgumentException("Invalid day '" + value + "'. Use MONDAY ... SUNDAY");
        }
    }

    private LocalDate parseDate(String value) {
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("date is required in format yyyy-MM-dd");
        }
        try {
            return LocalDate.parse(value.trim());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Invalid date '" + value + "'. Use format yyyy-MM-dd");
        }
    }
}
