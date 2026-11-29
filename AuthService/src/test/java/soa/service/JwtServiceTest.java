package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;

/** Unit tests for JWT generation, validation and expiry (JUnit 5 + AssertJ). */
class JwtServiceTest {

    private static final String SECRET = "cravedash-secret-key-for-jwt-authentication-2026";

    private final JwtService jwtService = new JwtService(SECRET, 3600000);

    @Test
    @DisplayName("Positive: generated token is valid and contains username and role")
    void generateAndValidate() {
        String token = jwtService.generateToken("ravi", "ADMIN");

        Claims claims = jwtService.validateToken(token);

        assertThat(token.split("\\.")).hasSize(3);
        assertThat(claims.getSubject()).isEqualTo("ravi");
        assertThat(jwtService.extractUsername(token)).isEqualTo("ravi");
        assertThat(jwtService.extractRole(token)).isEqualTo("ADMIN");
        assertThat(claims.getExpiration()).isAfter(claims.getIssuedAt());
        assertThat(jwtService.isTokenValid(token)).isTrue();
    }

    @Test
    @DisplayName("Old generateToken(username) still works and gives USER role")
    void defaultRoleIsUser() {
        String token = jwtService.generateToken("kiran");
        assertThat(jwtService.extractRole(token)).isEqualTo("USER");
    }

    @Test
    @DisplayName("Negative: expired token is rejected with ExpiredJwtException")
    void expiredTokenRejected() {
        JwtService shortLived = new JwtService(SECRET, -1000); // already expired
        String token = shortLived.generateToken("ravi", "USER");

        assertThatThrownBy(() -> jwtService.validateToken(token))
                .isInstanceOf(ExpiredJwtException.class);
        assertThat(jwtService.isTokenValid(token)).isFalse();
    }

    @Test
    @DisplayName("Negative: token that was changed (tampered) is rejected")
    void tamperedTokenRejected() {
        String token = jwtService.generateToken("ravi", "USER");
        String tampered = token.substring(0, token.length() - 3) + (token.endsWith("aaa") ? "bbb" : "aaa");

        assertThatThrownBy(() -> jwtService.validateToken(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Negative: token signed with another secret is rejected")
    void wrongSecretRejected() {
        JwtService other = new JwtService("another-secret-key-that-is-long-enough-for-hs256", 3600000);
        String token = other.generateToken("hacker", "ADMIN");

        assertThat(jwtService.isTokenValid(token)).isFalse();
    }

    @Test
    @DisplayName("Negative: random text is not a valid token")
    void garbageRejected() {
        assertThat(jwtService.isTokenValid("not-a-jwt")).isFalse();
        assertThat(jwtService.isTokenValid("")).isFalse();
    }
}
