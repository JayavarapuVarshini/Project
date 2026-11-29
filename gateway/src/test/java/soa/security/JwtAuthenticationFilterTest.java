package soa.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Date;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/** Unit tests for JWT validation and role-based access in the gateway. */
class JwtAuthenticationFilterTest {

    private static final String SECRET = "cravedash-secret-key-for-jwt-authentication-2026";
    private static final SecretKey KEY = Keys.hmacShaKeyFor(SECRET.getBytes());

    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(new JwtUtil(SECRET), true);

    private static String token(String user, String role, long validForMs) {
        return Jwts.builder()
                .subject(user)
                .claim("role", role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + validForMs))
                .signWith(KEY)
                .compact();
    }

    private MockHttpServletResponse run(String method, String path, String token, MockFilterChain chain) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    @DisplayName("Negative: no token -> 401")
    void missingToken() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run("GET", "/gateway/ORDERSERVICE/orders", null, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"code\":401").contains("Missing token");
        assertThat(chain.getRequest()).isNull(); // request was NOT forwarded
    }

    @Test
    @DisplayName("Positive: valid token -> request is forwarded and username is stored")
    void validToken() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run("GET", "/gateway/ORDERSERVICE/orders", token("ravi", "USER", 60000), chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
        assertThat(chain.getRequest().getAttribute(JwtAuthenticationFilter.ATTR_USERNAME)).isEqualTo("ravi");
        assertThat(chain.getRequest().getAttribute(JwtAuthenticationFilter.ATTR_ROLE)).isEqualTo("USER");
    }

    @Test
    @DisplayName("Negative: expired token -> 401 Token expired")
    void expiredToken() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run("GET", "/gateway/ORDERSERVICE/orders", token("ravi", "USER", -1000), chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("Token expired");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    @DisplayName("Negative: invalid token -> 401 Invalid token")
    void invalidToken() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run("GET", "/gateway/ORDERSERVICE/orders", "abc.def.ghi", chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("Invalid token");
    }

    @Test
    @DisplayName("Role-based: USER cannot add a restaurant (403), ADMIN can")
    void adminRequiredForRestaurantWrite() throws Exception {
        MockFilterChain userChain = new MockFilterChain();
        MockHttpServletResponse userResponse =
                run("POST", "/gateway/RESTAURANTSERVICE/restaurants", token("ravi", "USER", 60000), userChain);
        assertThat(userResponse.getStatus()).isEqualTo(403);
        assertThat(userChain.getRequest()).isNull();

        MockFilterChain adminChain = new MockFilterChain();
        MockHttpServletResponse adminResponse =
                run("POST", "/gateway/RESTAURANTSERVICE/restaurants", token("boss", "ADMIN", 60000), adminChain);
        assertThat(adminResponse.getStatus()).isEqualTo(200);
        assertThat(adminChain.getRequest()).isNotNull();
    }

    @Test
    @DisplayName("Role-based: USER can read restaurants and place orders")
    void userAllowedOperations() throws Exception {
        MockFilterChain chain1 = new MockFilterChain();
        assertThat(run("GET", "/gateway/RESTAURANTSERVICE/restaurants", token("ravi", "USER", 60000), chain1).getStatus())
                .isEqualTo(200);
        MockFilterChain chain2 = new MockFilterChain();
        assertThat(run("POST", "/gateway/ORDERSERVICE/orders", token("ravi", "USER", 60000), chain2).getStatus())
                .isEqualTo(200);
    }

    @Test
    @DisplayName("Admin rules for the traffic service")
    void trafficAdminRules() {
        assertThat(JwtAuthenticationFilter.requiresAdmin("PUT", "/gateway/traffic/rules/PEAK")).isTrue();
        assertThat(JwtAuthenticationFilter.requiresAdmin("POST", "/gateway/traffic/simulate")).isTrue();
        assertThat(JwtAuthenticationFilter.requiresAdmin("GET", "/gateway/traffic/status")).isFalse();
        assertThat(JwtAuthenticationFilter.requiresAdmin("GET", "/gateway/traffic/try/ravi")).isFalse();
        assertThat(JwtAuthenticationFilter.requiresAdmin("DELETE", "/gateway/restaurantservice/restaurants/1")).isTrue();
        assertThat(JwtAuthenticationFilter.requiresAdmin("POST", "/gateway/PAYMENTSERVICE/payments")).isFalse();
    }

    @Test
    @DisplayName("Public: /auth/login does not need a token")
    void authPathsArePublic() throws Exception {
        MockFilterChain chain = new MockFilterChain();
        MockHttpServletResponse response = run("POST", "/auth/login", null, chain);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(chain.getRequest()).isNotNull();
    }

    @Test
    @DisplayName("Security can be turned off with gateway.security.enabled=false")
    void disabled() throws Exception {
        JwtAuthenticationFilter off = new JwtAuthenticationFilter(new JwtUtil(SECRET), false);
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/gateway/ORDERSERVICE/orders");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        off.doFilter(request, response, chain);

        assertThat(chain.getRequest()).isNotNull();
    }
}
