package soa.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Role rules for the order tracking endpoints. */
class OrderAdminRulesTest {

    @Test
    @DisplayName("Changing an order status needs ADMIN; reading orders and placing an order does not")
    void orderRules() {
        assertThat(JwtAuthenticationFilter.requiresAdmin("PUT", "/gateway/ORDERSERVICE/orders/5/status")).isTrue();
        assertThat(JwtAuthenticationFilter.requiresAdmin("GET", "/gateway/ORDERSERVICE/orders/5")).isFalse();
        assertThat(JwtAuthenticationFilter.requiresAdmin("GET", "/gateway/ORDERSERVICE/orders/user/1")).isFalse();
        assertThat(JwtAuthenticationFilter.requiresAdmin("POST", "/gateway/ORDERSERVICE/orders")).isFalse();
        assertThat(JwtAuthenticationFilter.requiresAdmin("GET", "/gateway/RESTAURANTSERVICE/restaurants/1/menu")).isFalse();
    }
}
