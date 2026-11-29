package soa.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.Map;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import soa.model.Payment;
import soa.repository.PaymentRepository;

/** Unit tests for PaymentService (JUnit 5 + Mockito + AssertJ). */
class PaymentServiceTest {

    private final PaymentRepository repository = mock(PaymentRepository.class);
    private final PaymentService service = new PaymentService(repository);

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    @DisplayName("Positive: payment is saved with status SUCCESS")
    void makePayment() {
        when(repository.save(any(Payment.class))).thenAnswer(inv -> {
            Payment p = inv.getArgument(0);
            p.setPaymentId(7L);
            return p;
        });
        Payment payment = new Payment();
        payment.setOrderId(1L);
        payment.setUserId(2L);
        payment.setAmount(450.0);

        Map<String, Object> response = map(service.makePayment(payment));

        assertThat(response).containsEntry("code", 200)
                            .containsEntry("paymentId", 7L)
                            .containsEntry("status", "payment successful");
        assertThat(payment.getStatus()).isEqualTo("SUCCESS");
    }

    @Test
    @DisplayName("Negative: database error -> code 500 with message")
    void databaseError() {
        when(repository.save(any(Payment.class))).thenThrow(new RuntimeException("DB down"));

        assertThat(map(service.makePayment(new Payment())))
                .containsEntry("code", 500)
                .containsEntry("message", "DB down");
    }
}
