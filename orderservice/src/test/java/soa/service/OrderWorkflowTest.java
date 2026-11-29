package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.client.MenuItemInfo;
import soa.client.RestaurantClient;
import soa.exception.ServiceUnavailableException;
import soa.model.OrderItems;
import soa.model.Orders;
import soa.repository.OrdersRepository;

/**
 * Unit tests for the order workflow with the RESTAURANTSERVICE call mocked:
 * real prices, total, availability, restaurant check, service down, order tracking.
 */
class OrderWorkflowTest {

    private OrdersRepository repository;
    private RestaurantClient restaurantClient;
    private OrdersService service;

    @BeforeEach
    void setUp() {
        repository = mock(OrdersRepository.class);
        restaurantClient = mock(RestaurantClient.class);
        when(restaurantClient.isEnabled()).thenReturn(true);
        when(repository.save(any(Orders.class))).thenAnswer(inv -> {
            Orders o = inv.getArgument(0);
            o.setOrderId(50L);
            return o;
        });
        service = new OrdersService(repository, restaurantClient);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private static OrderItems item(Long itemId, int quantity) {
        OrderItems item = new OrderItems();
        item.setItemId(itemId);
        item.setQuantity(quantity);
        return item;
    }

    private static Orders order(OrderItems... items) {
        Orders orders = new Orders();
        orders.setUserId(1L);
        orders.setRestaurantId(3L);
        orders.setItems(List.of(items));
        return orders;
    }

    @Test
    @DisplayName("Positive: prices come from the restaurant service and the total is calculated")
    void totalFromMenuPrices() {
        when(restaurantClient.getMenuItem(10L)).thenReturn(new MenuItemInfo(10L, "Dosa", 80.0, 3L, true));
        when(restaurantClient.getMenuItem(11L)).thenReturn(new MenuItemInfo(11L, "Coffee", 50.0, 3L, true));
        Orders orders = order(item(10L, 2), item(11L, 1));

        Map<String, Object> response = map(service.placeOrder(orders));

        assertThat(response).containsEntry("code", 200)
                            .containsEntry("orderId", 50L)
                            .containsEntry("orderStatus", "PLACED")
                            .containsEntry("totalAmount", 210.0);
        assertThat(orders.getTotalAmount()).isEqualTo(210.0);
        assertThat(orders.getStatus()).isEqualTo("PLACED");
        assertThat(orders.getItems().get(0).getPrice()).isEqualTo(80.0);
        assertThat(orders.getItems().get(0).getName()).isEqualTo("Dosa");
    }

    @Test
    @DisplayName("Negative: price sent by the client is ignored, the menu price is used")
    void clientPriceIgnored() {
        when(restaurantClient.getMenuItem(10L)).thenReturn(new MenuItemInfo(10L, "Dosa", 80.0, 3L, true));
        OrderItems cheap = item(10L, 1);
        cheap.setPrice(1.0);

        Map<String, Object> response = map(service.placeOrder(order(cheap)));

        assertThat(response).containsEntry("totalAmount", 80.0);
    }

    @Test
    @DisplayName("Negative: menu item not found -> 404, nothing saved")
    void itemNotFound() {
        when(restaurantClient.getMenuItem(99L)).thenReturn(null);

        Map<String, Object> response = map(service.placeOrder(order(item(99L, 1))));

        assertThat(response).containsEntry("code", 404);
        verify(repository, never()).save(any(Orders.class));
    }

    @Test
    @DisplayName("Negative: item not available -> 400")
    void itemNotAvailable() {
        when(restaurantClient.getMenuItem(10L)).thenReturn(new MenuItemInfo(10L, "Dosa", 80.0, 3L, false));

        assertThat(map(service.placeOrder(order(item(10L, 1))))).containsEntry("code", 400);
        verify(repository, never()).save(any(Orders.class));
    }

    @Test
    @DisplayName("Negative: item of another restaurant -> 400")
    void itemOfOtherRestaurant() {
        when(restaurantClient.getMenuItem(10L)).thenReturn(new MenuItemInfo(10L, "Dosa", 80.0, 7L, true));

        assertThat(map(service.placeOrder(order(item(10L, 1))))).containsEntry("code", 400);
    }

    @Test
    @DisplayName("Negative: quantity 0 -> 400")
    void zeroQuantity() {
        assertThat(map(service.placeOrder(order(item(10L, 0))))).containsEntry("code", 400);
        verify(repository, never()).save(any(Orders.class));
    }

    @Test
    @DisplayName("Negative: missing restaurantId -> 400")
    void missingRestaurant() {
        Orders orders = order(item(10L, 1));
        orders.setRestaurantId(null);

        assertThat(map(service.placeOrder(orders))).containsEntry("code", 400);
    }

    @Test
    @DisplayName("Negative: restaurant service down -> 503")
    void restaurantServiceDown() {
        when(restaurantClient.getMenuItem(10L)).thenThrow(new ServiceUnavailableException("RESTAURANTSERVICE is not reachable"));

        assertThat(map(service.placeOrder(order(item(10L, 1))))).containsEntry("code", 503);
        verify(repository, never()).save(any(Orders.class));
    }

    @Test
    @DisplayName("Positive: order tracking PLACED -> PAID")
    void updateStatus() {
        Orders existing = order(item(10L, 1));
        existing.setOrderId(5L);
        existing.setStatus("PLACED");
        when(repository.findById(5L)).thenReturn(Optional.of(existing));

        Map<String, Object> response = service.updateStatus(5L, "paid");

        assertThat(response).containsEntry("code", 200)
                            .containsEntry("previousStatus", "PLACED")
                            .containsEntry("orderStatus", "PAID");
        assertThat(existing.getStatus()).isEqualTo("PAID");
    }

    @Test
    @DisplayName("Negative: unknown status -> 400, unknown order -> 404, delivered order -> 409")
    void updateStatusErrors() {
        Orders delivered = order(item(10L, 1));
        delivered.setStatus("DELIVERED");
        when(repository.findById(6L)).thenReturn(Optional.of(delivered));
        when(repository.findById(404L)).thenReturn(Optional.empty());

        assertThat(service.updateStatus(6L, "FLYING")).containsEntry("code", 400);
        assertThat(service.updateStatus(404L, "PAID")).containsEntry("code", 404);
        assertThat(service.updateStatus(6L, "PREPARING")).containsEntry("code", 409);
    }

    @Test
    @DisplayName("Negative: paying an already paid order -> 409")
    void alreadyPaid() {
        Orders paid = order(item(10L, 1));
        paid.setStatus("PAID");
        when(repository.findById(8L)).thenReturn(Optional.of(paid));

        assertThat(service.updateStatus(8L, "PAID")).containsEntry("code", 409);
    }

    @Test
    @DisplayName("Positive: get one order and the orders of a user")
    void getOrders() {
        Orders existing = order(item(10L, 1));
        when(repository.findById(5L)).thenReturn(Optional.of(existing));
        when(repository.findById(6L)).thenReturn(Optional.empty());
        when(repository.findByUserId(1L)).thenReturn(List.of(existing));

        assertThat(service.getOrder(5L)).containsEntry("code", 200).containsEntry("order", existing);
        assertThat(service.getOrder(6L)).containsEntry("code", 404);
        assertThat((List<?>) service.getOrdersByUser(1L).get("orders")).hasSize(1);
    }
}
