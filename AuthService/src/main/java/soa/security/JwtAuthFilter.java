package soa.security;

import java.io.IOException;
import java.util.List;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import soa.service.JwtService;

/**
 * Reads "Authorization: Bearer <token>", validates the JWT and puts the user
 * (with ROLE_USER / ROLE_ADMIN) into the Spring Security context.
 * Expired or invalid tokens get a 401 JSON response.
 */
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    public JwtAuthFilter(JwtService jwtService) {
        this.jwtService = jwtService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // login and register are public: an old/expired token sent there must not block them
        String path = request.getRequestURI();
        return path.endsWith("/auth/login") || path.endsWith("/auth/register");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        String header = request.getHeader("Authorization");

        if (header == null || !header.startsWith("Bearer ")) {
            chain.doFilter(request, response); // no token -> Spring Security decides (401 for protected URLs)
            return;
        }

        String token = header.substring(7).trim();
        try {
            Claims claims = jwtService.validateToken(token);
            Object roleClaim = claims.get(JwtService.ROLE_CLAIM);
            String role = roleClaim == null ? "USER" : roleClaim.toString();

            UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken(
                    claims.getSubject(), null, List.of(new SimpleGrantedAuthority("ROLE_" + role)));
            SecurityContextHolder.getContext().setAuthentication(auth);

        } catch (ExpiredJwtException e) {
            SecurityResponses.write(response, 401, "Token expired. Please login again.");
            return;
        } catch (JwtException | IllegalArgumentException e) {
            SecurityResponses.write(response, 401, "Invalid token");
            return;
        }

        chain.doFilter(request, response);
    }
}
