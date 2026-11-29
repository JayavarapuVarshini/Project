package soa.security;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.Locale;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Gateway security: every /gateway/** request must have a valid JWT.
 *
 *  - no token / invalid token / expired token  -> 401
 *  - USER trying an ADMIN operation            -> 403
 *
 * ADMIN operations:
 *  - POST / PUT / DELETE on RESTAURANTSERVICE (add, update, delete restaurants and menu items)
 *  - changing traffic rules (everything under /gateway/traffic except GET and /gateway/traffic/try)
 *  - changing an order status: PUT /gateway/ORDERSERVICE/orders/{id}/status
 *
 * /auth/login and /auth/register stay public.
 */
@Component
@Order(1)
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    public static final String ATTR_USERNAME = "gateway.username";
    public static final String ATTR_ROLE = "gateway.role";

    private final JwtUtil jwtUtil;
    private final boolean enabled;

    public JwtAuthenticationFilter(JwtUtil jwtUtil, @Value("${gateway.security.enabled:true}") boolean enabled) {
        this.jwtUtil = jwtUtil;
        this.enabled = enabled;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !enabled || !path(request).startsWith("/gateway/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");
        if (header == null || !header.startsWith("Bearer ")) {
            write(response, 401, "Missing token. Login with POST /auth/login and send header Authorization: Bearer <token>");
            return;
        }

        Claims claims;
        try {
            claims = jwtUtil.validate(header.substring(7).trim());
        } catch (ExpiredJwtException e) {
            write(response, 401, "Token expired. Please login again.");
            return;
        } catch (JwtException | IllegalArgumentException e) {
            write(response, 401, "Invalid token");
            return;
        }

        Object roleClaim = claims.get("role");
        String role = roleClaim == null ? "USER" : roleClaim.toString().toUpperCase(Locale.ROOT);

        if (requiresAdmin(request.getMethod(), path(request)) && !"ADMIN".equals(role)) {
            write(response, 403, "Access denied: ADMIN role required for " + request.getMethod() + " " + path(request));
            return;
        }

        request.setAttribute(ATTR_USERNAME, claims.getSubject());
        request.setAttribute(ATTR_ROLE, role);
        chain.doFilter(request, response);
    }

    /** Role-based rules of the gateway. */
    static boolean requiresAdmin(String method, String path) {
        String p = path.toLowerCase(Locale.ROOT);
        boolean write = !"GET".equalsIgnoreCase(method);

        if (p.startsWith("/gateway/restaurantservice/") && write) {
            return true;
        }
        if (p.startsWith("/gateway/traffic/") && write && !p.startsWith("/gateway/traffic/try/")) {
            return true;
        }
        // order tracking: only the restaurant admin changes the status (PAID is set by the payment service directly)
        if (p.startsWith("/gateway/orderservice/") && "PUT".equalsIgnoreCase(method)) {
            return true;
        }
        return false;
    }

    private static String path(HttpServletRequest request) {
        String uri = request.getRequestURI();
        String context = request.getContextPath();
        if (context != null && !context.isEmpty() && uri.startsWith(context)) {
            uri = uri.substring(context.length());
        }
        return uri;
    }

    public static void write(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType("application/json");
        response.setCharacterEncoding("UTF-8");
        String error = status == 401 ? "Unauthorized" : status == 403 ? "Forbidden"
                : status == 503 ? "Service Unavailable" : "Error";
        response.getWriter().write("{\"code\":" + status
                + ",\"error\":\"" + error + "\""
                + ",\"message\":\"" + message.replace("\"", "'") + "\""
                + ",\"timestamp\":\"" + LocalDateTime.now() + "\"}");
    }
}
