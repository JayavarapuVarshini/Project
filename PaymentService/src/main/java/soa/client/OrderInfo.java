package soa.client;

/** The parts of an order that the payment service needs. */
public record OrderInfo(Long orderId, Long userId, Double totalAmount, String status) {
}
