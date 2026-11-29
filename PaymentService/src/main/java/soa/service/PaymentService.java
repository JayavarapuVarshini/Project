package soa.service;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import soa.client.OrderClient;
import soa.client.OrderInfo;
import soa.exception.ServiceUnavailableException;
import soa.model.Payment;
import soa.repository.PaymentRepository;

@Service
public class PaymentService {

    public static final List<String> METHODS = List.of("UPI", "CARD", "NETBANKING", "CASH");

    PaymentRepository PR;
    // calls ORDERSERVICE; null = no order check (used by simple unit tests)
    OrderClient orderClient;

    public PaymentService(PaymentRepository PR)
    {
        this.PR = PR;
        this.orderClient = null;
    }

    public PaymentService(PaymentRepository PR, OrderClient orderClient)
    {
        this.PR = PR;
        this.orderClient = orderClient;
    }

    @Autowired
    public PaymentService(PaymentRepository PR, ObjectProvider<OrderClient> orderClient)
    {
        this(PR, orderClient.getIfAvailable());
    }

    private boolean checkOrder()
    {
        return orderClient != null && orderClient.isEnabled();
    }

    private static Map<String, Object> error(int code, String message)
    {
        Map<String, Object> response = new HashMap<>();
        response.put("code", code);
        response.put("message", message);
        return response;
    }

    /**
     * Pays an order:
     * 1. asks ORDERSERVICE for the order: it must exist, belong to this user, not be paid/cancelled,
     *    and the amount must be the order total
     * 2. an order can only be paid once
     * 3. saves the payment (SUCCESS) and tells ORDERSERVICE to set the order to PAID
     */
    public Object makePayment(Payment payment)
    {
        Map<String, Object> response = new HashMap<>();

        try
        {
            String method = payment.getPaymentMethod() == null ? "UPI" : payment.getPaymentMethod().trim().toUpperCase();
            if (!METHODS.contains(method))
                return error(400, "paymentMethod must be one of " + METHODS);

            if (checkOrder())
            {
                OrderInfo order = orderClient.getOrder(payment.getOrderId());
                if (order == null)
                    return error(404, "Order " + payment.getOrderId() + " not found");
                if ("PAID".equals(order.status()))
                    return error(409, "Order " + payment.getOrderId() + " is already paid");
                if ("CANCELLED".equals(order.status()))
                    return error(409, "Order " + payment.getOrderId() + " is cancelled");
                if (order.userId() != null && payment.getUserId() != null && !order.userId().equals(payment.getUserId()))
                    return error(400, "Order " + payment.getOrderId() + " belongs to another user");
                if (order.totalAmount() != null && order.totalAmount() > 0
                        && Math.abs(order.totalAmount() - payment.getAmount()) > 0.01)
                    return error(400, "Amount must be " + order.totalAmount() + " (the order total)");
            }

            if (payment.getOrderId() != null && PR.existsByOrderIdAndStatus(payment.getOrderId(), "SUCCESS"))
                return error(409, "Order " + payment.getOrderId() + " is already paid");

            payment.setPaymentMethod(method);
            payment.setPaidAt(LocalDateTime.now().toString());
            payment.setStatus("SUCCESS");

            PR.save(payment);

            boolean orderUpdated = checkOrder() && orderClient.markPaid(payment.getOrderId());

            response.put("code", 200);
            response.put("paymentId", payment.getPaymentId());
            response.put("status", "payment successful");
            response.put("paymentMethod", method);
            response.put("orderStatusUpdated", orderUpdated);
            if (orderUpdated)
                response.put("orderStatus", "PAID");
        }
        catch(ServiceUnavailableException e)
        {
            response.put("code", 503);
            response.put("message", e.getMessage());
        }
        catch(Exception e)
        {
            response.put("code", 500);
            response.put("message", e.getMessage());
        }

        return response;
    }

    /** All payments of one order. */
    public Map<String, Object> getPaymentsByOrder(Long orderId)
    {
        Map<String, Object> response = new HashMap<>();
        response.put("code", 200);
        response.put("orderId", orderId);
        response.put("payments", PR.findByOrderId(orderId));
        return response;
    }
}
