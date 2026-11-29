package soa.traffic;

import java.io.IOException;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import soa.security.JwtAuthenticationFilter;

/**
 * Traffic control in the gateway: runs after the JWT filter. Before a /gateway/** request is
 * forwarded, the traffic service is asked if this customer is still within the limit for today
 * (stricter limits on peak days). If not, the gateway answers 429 Too Many Requests and the
 * microservice is never called.
 */
@Component
@Order(2)
public class TrafficLimitFilter extends OncePerRequestFilter {

    private static final List<String> COPIED_HEADERS =
            List.of("X-RateLimit-Limit", "X-RateLimit-Remaining", "X-Traffic-Day-Type", "Retry-After");

    private final TrafficClient trafficClient;
    private final boolean enabled;
    private final boolean failOpen;

    public TrafficLimitFilter(TrafficClient trafficClient,
                              @Value("${traffic.enabled:true}") boolean enabled,
                              @Value("${traffic.fail-open:true}") boolean failOpen) {
        this.trafficClient = trafficClient;
        this.enabled = enabled;
        this.failOpen = failOpen;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        // traffic endpoints themselves are not counted (so status can always be viewed)
        return !enabled || !path.startsWith("/gateway/") || path.startsWith("/gateway/traffic/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String customerId = customerId(request);
        TrafficResult result = trafficClient.check(customerId, request.getRequestURI());

        if (result == null) {
            if (failOpen) {
                response.setHeader("X-Traffic-Check", "SKIPPED");
                chain.doFilter(request, response);
            } else {
                JwtAuthenticationFilter.write(response, 503, "Traffic service is not available, please try again later");
            }
            return;
        }

        copyHeaders(result.headers(), response);

        if (!result.allowed()) {
            response.setStatus(429);
            response.setContentType("application/json");
            response.setCharacterEncoding("UTF-8");
            response.getWriter().write(result.body() == null
                    ? "{\"code\":429,\"message\":\"Too many requests\"}" : result.body());
            return;
        }

        chain.doFilter(request, response);
    }

    /** The logged-in username (from the JWT); falls back to X-Customer-Id header or client IP. */
    static String customerId(HttpServletRequest request) {
        Object username = request.getAttribute(JwtAuthenticationFilter.ATTR_USERNAME);
        if (username != null) {
            return username.toString();
        }
        String header = request.getHeader("X-Customer-Id");
        if (header != null && !header.isBlank()) {
            return header.trim();
        }
        return "ip-" + request.getRemoteAddr();
    }

    private static void copyHeaders(HttpHeaders from, HttpServletResponse to) {
        if (from == null) {
            return;
        }
        for (String name : COPIED_HEADERS) {
            String value = from.getFirst(name);
            if (value != null) {
                to.setHeader(name, value);
            }
        }
    }
}
