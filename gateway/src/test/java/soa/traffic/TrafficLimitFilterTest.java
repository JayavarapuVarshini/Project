package soa.traffic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import soa.security.JwtAuthenticationFilter;

/** Unit tests for the gateway traffic filter with a mocked traffic service client. */
class TrafficLimitFilterTest {

    private TrafficClient trafficClient;

    @BeforeEach
    void setUp() {
        trafficClient = mock(TrafficClient.class);
    }

    private MockHttpServletRequest request(String path, String user) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        if (user != null) {
            request.setAttribute(JwtAuthenticationFilter.ATTR_USERNAME, user);
        }
        return request;
    }

    private static HttpHeaders headers(String remaining, String dayType) {
        HttpHeaders headers = new HttpHeaders();
        headers.set("X-RateLimit-Limit", "5");
        headers.set("X-RateLimit-Remaining", remaining);
        headers.set("X-Traffic-Day-Type", dayType);
        return headers;
    }

    @Test
    @DisplayName("Positive: allowed request is forwarded and rate limit headers are added")
    void allowed() throws Exception {
        when(trafficClient.check(eq("ravi"), anyString()))
                .thenReturn(new TrafficResult(200, "{\"code\":200}", headers("4", "PEAK")));
        TrafficLimitFilter filter = new TrafficLimitFilter(trafficClient, true, true);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("/gateway/ORDERSERVICE/orders", "ravi"), response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getHeader("X-RateLimit-Remaining")).isEqualTo("4");
        assertThat(response.getHeader("X-Traffic-Day-Type")).isEqualTo("PEAK");
    }

    @Test
    @DisplayName("Negative: limit reached -> 429 and the microservice is not called")
    void blocked() throws Exception {
        HttpHeaders h = headers("0", "PEAK");
        h.set("Retry-After", "42");
        when(trafficClient.check(eq("ravi"), anyString()))
                .thenReturn(new TrafficResult(429, "{\"code\":429,\"decision\":{\"allowed\":false}}", h));
        TrafficLimitFilter filter = new TrafficLimitFilter(trafficClient, true, true);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("/gateway/ORDERSERVICE/orders", "ravi"), response, chain);

        assertThat(response.getStatus()).isEqualTo(429);
        assertThat(response.getHeader("Retry-After")).isEqualTo("42");
        assertThat(response.getContentAsString()).contains("\"allowed\":false");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    @DisplayName("Traffic service down + fail-open -> request still goes through")
    void failOpen() throws Exception {
        when(trafficClient.check(anyString(), anyString())).thenReturn(null);
        TrafficLimitFilter filter = new TrafficLimitFilter(trafficClient, true, true);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("/gateway/ORDERSERVICE/orders", "ravi"), response, chain);

        assertThat(chain.getRequest()).isNotNull();
        assertThat(response.getHeader("X-Traffic-Check")).isEqualTo("SKIPPED");
    }

    @Test
    @DisplayName("Negative: traffic service down + fail-closed -> 503")
    void failClosed() throws Exception {
        when(trafficClient.check(anyString(), anyString())).thenReturn(null);
        TrafficLimitFilter filter = new TrafficLimitFilter(trafficClient, true, false);
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request("/gateway/ORDERSERVICE/orders", "ravi"), response, chain);

        assertThat(response.getStatus()).isEqualTo(503);
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    @DisplayName("Traffic endpoints and /auth are not counted")
    void notCountedPaths() throws Exception {
        TrafficLimitFilter filter = new TrafficLimitFilter(trafficClient, true, true);

        filter.doFilter(request("/gateway/traffic/status", "ravi"), new MockHttpServletResponse(), new MockFilterChain());
        filter.doFilter(request("/auth/login", null), new MockHttpServletResponse(), new MockFilterChain());

        verifyNoInteractions(trafficClient);
    }

    @Test
    @DisplayName("Customer id comes from the JWT user, else X-Customer-Id header, else IP")
    void customerIdResolution() throws Exception {
        assertThat(TrafficLimitFilter.customerId(request("/gateway/x/y", "ravi"))).isEqualTo("ravi");

        MockHttpServletRequest withHeader = request("/gateway/x/y", null);
        withHeader.addHeader("X-Customer-Id", "cust-7");
        assertThat(TrafficLimitFilter.customerId(withHeader)).isEqualTo("cust-7");

        MockHttpServletRequest anonymous = request("/gateway/x/y", null);
        anonymous.setRemoteAddr("10.0.0.5");
        assertThat(TrafficLimitFilter.customerId(anonymous)).isEqualTo("ip-10.0.0.5");

        when(trafficClient.check(anyString(), anyString())).thenReturn(new TrafficResult(200, "{}", new HttpHeaders()));
        new TrafficLimitFilter(trafficClient, true, true)
                .doFilter(request("/gateway/ORDERSERVICE/orders", "meena"), new MockHttpServletResponse(), new MockFilterChain());
        verify(trafficClient).check("meena", "/gateway/ORDERSERVICE/orders");
    }
}
