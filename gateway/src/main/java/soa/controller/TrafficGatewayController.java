package soa.controller;

import java.util.Map;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import soa.service.GatewayService;

/**
 * Gateway routes for the traffic control service (found through Eureka).
 * GET endpoints: any logged-in user. Changing rules: ADMIN only (checked in JwtAuthenticationFilter).
 */
@RestController
@RequestMapping("gateway/traffic")
public class TrafficGatewayController {

    GatewayService GS;
    String serviceId;

    public TrafficGatewayController(GatewayService GS,
                                    @Value("${traffic.service-id:TRAFFICSERVICE}") String serviceId) {
        this.GS = GS;
        this.serviceId = serviceId;
    }

    private ResponseEntity<Object> call(HttpMethod method, String operation, Object body) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_JSON)
                .body(GS.invokeService(method, serviceId, "traffic/" + operation, body));
    }

    @GetMapping("status")
    public ResponseEntity<Object> status() {
        return call(HttpMethod.GET, "status", null);
    }

    @GetMapping("rules")
    public ResponseEntity<Object> rules() {
        return call(HttpMethod.GET, "rules", null);
    }

    @GetMapping("report")
    public ResponseEntity<Object> report() {
        return call(HttpMethod.GET, "report", null);
    }

    @GetMapping("customers/{customerId}")
    public ResponseEntity<Object> customer(@PathVariable String customerId) {
        return call(HttpMethod.GET, "customers/" + customerId, null);
    }

    @GetMapping("try/{customerId}")
    public ResponseEntity<Object> tryRequest(@PathVariable String customerId) {
        return call(HttpMethod.GET, "try/" + customerId, null);
    }

    @PostMapping("check")
    public ResponseEntity<Object> check(@RequestBody Map<String, Object> body) {
        return call(HttpMethod.POST, "check", body);
    }

    @PutMapping("rules/{dayType}")
    public ResponseEntity<Object> updateRule(@PathVariable String dayType, @RequestBody Map<String, Object> body) {
        return call(HttpMethod.PUT, "rules/" + dayType, body);
    }

    @PutMapping("peak-days")
    public ResponseEntity<Object> peakDays(@RequestBody Map<String, Object> body) {
        return call(HttpMethod.PUT, "peak-days", body);
    }

    @PostMapping("special-dates")
    public ResponseEntity<Object> addSpecialDate(@RequestBody Map<String, Object> body) {
        return call(HttpMethod.POST, "special-dates", body);
    }

    @DeleteMapping("special-dates/{date}")
    public ResponseEntity<Object> removeSpecialDate(@PathVariable String date) {
        return call(HttpMethod.DELETE, "special-dates/" + date, null);
    }

    @PostMapping("simulate")
    public ResponseEntity<Object> simulate(@RequestBody Map<String, Object> body) {
        return call(HttpMethod.POST, "simulate", body);
    }

    @DeleteMapping("simulate")
    public ResponseEntity<Object> stopSimulate() {
        return call(HttpMethod.DELETE, "simulate", null);
    }

    @PostMapping("reset")
    public ResponseEntity<Object> reset() {
        return call(HttpMethod.POST, "reset", null);
    }
}
