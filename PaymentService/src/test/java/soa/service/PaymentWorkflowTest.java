package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.client.OrderClient;
import soa.client.OrderInfo;
import soa.exception.ServiceUnavailableException;
import soa.model.Payment;
import soa.repository.PaymentRepository;

/**
 * Unit tests for the payment workflow with the ORDERSERVICE call mocked:
 * order must exist, amount must match, no double payment, order is marked PAID.
 */
class PaymentWorkflowTest {

    private PaymentRepository repository;
    private OrderClient orderClient;
    private PaymentService service;

    @BeforeEach
    void setUp() {
        repository = mock(PaymentRepository.class);
        orderClient = mock(OrderClient.class);
        when(orderClient.isEnabled()).thenReturn(true);
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setPaymentId(11L);
            return p;
        });
        service = new PaymentService(repository, orderClient);
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    private static Payment payment(double amount) {
        Payment payment = new Payment();
        payment.setOrderId(5L);
        payment.setUserId(1L);
        payment.setAmount(amount);
        return payment;
    }

    @Test
    @DisplayName("Positive: correct amount -> payment saved and order marked PAID")
    void paysAndMarksOrderPaid() {
        when(orderClient.getOrder(5L)).thenReturn(new OrderInfo(5L, 1L, 160.0, "PLACED"));
        when(orderClient.markPaid(5L)).thenReturn(true);
        Payment payment = payment(160.0);

        Map<String, Object> response = map(service.makePayment(payment));

        assertThat(response).containsEntry("code", 200)
                            .containsEntry("paymentId", 11L)
                            .containsEntry("status", "payment successful")
                            .containsEntry("paymentMethod", "UPI")
                            .containsEntry("orderStatus", "PAID")
                            .containsEntry("orderStatusUpdated", true);
        assertThat(payment.getStatus()).isEqualTo("SUCCESS");
        assertThat(payment.getPaidAt()).isNotNull();
        verify(orderClient).markPaid(5L);
    }

    @Test
    @DisplayName("Negative: order does not exist -> 404, nothing saved")
    void orderNotFound() {
        when(orderClient.getOrder(5L)).thenReturn(null);

        assertThat(map(service.makePayment(payment(160.0)))).containsEntry("code", 404);
        verify(repository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("Negative: amount is not the order total -> 400")
    void wrongAmount() {
        when(orderClient.getOrder(5L)).thenReturn(new OrderInfo(5L, 1L, 160.0, "PLACED"));

        assertThat(map(service.makePayment(payment(100.0)))).containsEntry("code", 400);
        verify(repository, never()).save(any(Payment.class));
        verify(orderClient, never()).markPaid(anyLong());
    }

    @Test
    @DisplayName("Negative: order of another user -> 400")
    void otherUser() {
        when(orderClient.getOrder(5L)).thenReturn(new OrderInfo(5L, 2L, 160.0, "PLACED"));

        assertThat(map(service.makePayment(payment(160.0)))).containsEntry("code", 400);
    }

    @Test
    @DisplayName("Negative: order already paid -> 409")
    void alreadyPaidOrder() {
        when(orderClient.getOrder(5L)).thenReturn(new OrderInfo(5L, 1L, 160.0, "PAID"));

        assertThat(map(service.makePayment(payment(160.0)))).containsEntry("code", 409);
    }

    @Test
    @DisplayName("Negative: second successful payment for the same order -> 409")
    void duplicatePayment() {
        when(orderClient.getOrder(5L)).thenReturn(new OrderInfo(5L, 1L, 160.0, "PLACED"));
        when(repository.existsByOrderIdAndStatus(5L, "SUCCESS")).thenReturn(true);

        assertThat(map(service.makePayment(payment(160.0)))).containsEntry("code", 409);
        verify(repository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("Negative: unknown payment method -> 400")
    void unknownMethod() {
        Payment payment = payment(160.0);
        payment.setPaymentMethod("BITCOIN");

        assertThat(map(service.makePayment(payment))).containsEntry("code", 400);
    }

    @Test
    @DisplayName("Negative: order service down -> 503, nothing saved")
    void orderServiceDown() {
        when(orderClient.getOrder(5L)).thenThrow(new ServiceUnavailableException("ORDERSERVICE is not reachable"));

        assertThat(map(service.makePayment(payment(160.0)))).containsEntry("code", 503);
        verify(repository, never()).save(any(Payment.class));
    }

    @Test
    @DisplayName("Positive: payment kept even if the order status could not be updated")
    void statusUpdateFails() {
        when(orderClient.getOrder(5L)).thenReturn(new OrderInfo(5L, 1L, 160.0, "PLACED"));
        when(orderClient.markPaid(5L)).thenReturn(false);

        Map<String, Object> response = map(service.makePayment(payment(160.0)));

        assertThat(response).containsEntry("code", 200).containsEntry("orderStatusUpdated", false);
        assertThat(response).doesNotContainKey("orderStatus");
    }
}
