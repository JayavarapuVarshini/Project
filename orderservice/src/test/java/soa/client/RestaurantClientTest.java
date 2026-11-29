package soa.client;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** Contract test: the JSON of RESTAURANTSERVICE GET /api/menuitems/{id} is read correctly. */
class RestaurantClientTest {

    @Test
    @DisplayName("Contract: menuItem fields are mapped (id, name, price, restaurantId, available)")
    void readsMenuItem() {
        Map<String, Object> json = Map.of("code", 200, "menuItem",
                Map.of("id", 4, "name", "Idli", "price", 40.5, "restaurantId", 2, "available", true));

        MenuItemInfo item = RestaurantClient.toMenuItem(json);

        assertThat(item).isNotNull();
        assertThat(item.id()).isEqualTo(4L);
        assertThat(item.name()).isEqualTo("Idli");
        assertThat(item.price()).isEqualTo(40.5);
        assertThat(item.restaurantId()).isEqualTo(2L);
        assertThat(item.available()).isTrue();
    }

    @Test
    @DisplayName("Negative: missing menuItem / empty body -> null")
    void missingItem() {
        assertThat(RestaurantClient.toMenuItem(Map.of("code", 404, "message", "not found"))).isNull();
        assertThat(RestaurantClient.toMenuItem(null)).isNull();
    }
}
