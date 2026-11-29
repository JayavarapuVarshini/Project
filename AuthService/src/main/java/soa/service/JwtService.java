package soa.service;

import java.util.Date;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

import javax.crypto.SecretKey;

/**
 * JWT generation and validation.
 * Secret and expiry time come from application.properties (jwt.secret, jwt.expiration-ms).
 */
@Service
public class JwtService {

    public static final String ROLE_CLAIM = "role";

    private final SecretKey key;
    private final long expirationMs;

    public JwtService(
            @Value("${jwt.secret:cravedash-secret-key-for-jwt-authentication-2026}") String secret,
            @Value("${jwt.expiration-ms:3600000}") long expirationMs) {
        this.key = Keys.hmacShaKeyFor(secret.getBytes());
        this.expirationMs = expirationMs;
    }

    /** Token with the default USER role (kept for the existing code). */
    public String generateToken(String username) {
        return generateToken(username, "USER");
    }

    /** Token that also carries the user's role (USER / ADMIN). */
    public String generateToken(String username, String role) {

        return Jwts.builder()
                .subject(username)
                .claim(ROLE_CLAIM, role == null ? "USER" : role)
                .issuedAt(new Date())
                .expiration(new Date(System.currentTimeMillis() + expirationMs))
                .signWith(key)
                .compact();
    }

    /**
     * Validates the signature and the expiry time.
     * Throws io.jsonwebtoken.ExpiredJwtException when the token has expired and
     * io.jsonwebtoken.JwtException when it is invalid or was changed.
     */
    public Claims validateToken(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** true if the token is valid and not expired. */
    public boolean isTokenValid(String token) {
        try {
            validateToken(token);
            return true;
        } catch (RuntimeException e) {
            return false;
        }
    }

    public String extractUsername(String token) {
        return validateToken(token).getSubject();
    }

    public String extractRole(String token) {
        Object role = validateToken(token).get(ROLE_CLAIM);
        return role == null ? "USER" : role.toString();
    }

    public long getExpirationMs() {
        return expirationMs;
    }
}
