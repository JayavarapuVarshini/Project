package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.model.OrderItems;
import soa.model.Orders;
import soa.repository.OrdersRepository;

/** Unit tests for OrdersService (JUnit 5 + Mockito + AssertJ). */
class OrdersServiceTest {

    private OrdersRepository repository;
    private OrdersService service;

    @BeforeEach
    void setUp() {
        repository = mock(OrdersRepository.class);
        service = new OrdersService(repository);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private static Orders order() {
        OrderItems item = new OrderItems();
        item.setItemId(10L);
        item.setName("Biryani");
        item.setQuantity(2);
        Orders orders = new Orders();
        orders.setUserId(1L);
        orders.setRestaurantId(3L);
        orders.setItems(List.of(item));
        return orders;
    }

    @Test
    @DisplayName("Positive: place order links every item to its order and saves it")
    void placeOrder() {
        when(repository.save(any(Orders.class))).thenAnswer(inv -> {
            Orders o = inv.getArgument(0);
            o.setOrderId(100L);
            return o;
        });
        Orders orders = order();

        Map<String, Object> response = map(service.placeOrder(orders));

        assertThat(response).containsEntry("code", 200)
                            .containsEntry("orderId", 100L)
                            .containsEntry("status", "order placed successfully");
        assertThat(orders.getItems()).allSatisfy(i -> assertThat(i.getOrders()).isSameAs(orders));
    }

    @Test
    @DisplayName("Negative: order without items -> code 500, nothing saved")
    void orderWithoutItems() {
        Orders orders = new Orders();
        orders.setUserId(1L);

        Map<String, Object> response = map(service.placeOrder(orders));

        assertThat(response).containsEntry("code", 500).containsKey("message");
        verify(repository, never()).save(any(Orders.class));
    }

    @Test
    @DisplayName("Positive: get all orders")
    void getAllOrders() {
        when(repository.findAll()).thenReturn(List.of(order()));

        Map<String, Object> response = map(service.getAllOrders());

        assertThat(response).containsEntry("code", 200);
        assertThat((List<?>) response.get("orders")).hasSize(1);
    }

    @Test
    @DisplayName("Negative: database error while reading -> code 500")
    void databaseError() {
        when(repository.findAll()).thenThrow(new RuntimeException("DB down"));

        assertThat(map(service.getAllOrders())).containsEntry("code", 500).containsEntry("message", "DB down");
    }
}
