package soa.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Contract test: the JSON of ORDERSERVICE GET /api/orders/{id} is read correctly. */
class OrderClientTest {

    @Test
    @DisplayName("Contract: order fields are mapped (orderId, userId, totalAmount, status)")
    void readsOrder() {
        Map<String, Object> json = Map.of("code", 200, "order",
                Map.of("orderId", 9, "userId", 3, "totalAmount", 160.0, "status", "PLACED"));

        OrderInfo order = OrderClient.toOrder(json);

        assertThat(order).isNotNull();
        assertThat(order.orderId()).isEqualTo(9L);
        assertThat(order.userId()).isEqualTo(3L);
        assertThat(order.totalAmount()).isEqualTo(160.0);
        assertThat(order.status()).isEqualTo("PLACED");
    }

    @Test
    @DisplayName("Negative: old order without total -> totalAmount null; no order -> null")
    void missingValues() {
        OrderInfo order = OrderClient.toOrder(Map.of("code", 200, "order", Map.of("orderId", 1)));
        assertThat(order.totalAmount()).isNull();
        assertThat(OrderClient.toOrder(Map.of("code", 404))).isNull();
    }
}
