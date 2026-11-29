package soa.traffic;

import org.springframework.http.HttpHeaders;

/** Answer from the traffic service: HTTP status (200 or 429), JSON body and rate limit headers. */
public record TrafficResult(int status, String body, HttpHeaders headers) {

    public boolean allowed() {
        return status != 429;
    }
}
