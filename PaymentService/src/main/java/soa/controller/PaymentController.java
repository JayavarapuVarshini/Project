package soa.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import soa.model.Payment;
import soa.service.PaymentService;

@RestController
@RequestMapping("api")
public class PaymentController {

    PaymentService PS;

    public PaymentController(PaymentService PS)
    {
        this.PS = PS;
    }

    /** Uses the "code" of the service response as the real HTTP status (200, 400, 404, 409, 503 ...). */
    private static ResponseEntity<Object> respond(Object result)
    {
        int code = 200;
        if (result instanceof Map<?, ?> map && map.get("code") instanceof Integer status)
            code = status;
        return ResponseEntity.status(code).body(result);
    }

    @PostMapping("payments")
    public ResponseEntity<Object> makePayment(@Valid @RequestBody Payment payment)
    {
        return respond(PS.makePayment(payment));
    }

    // GET /api/payments/order/{orderId} -> payments of one order
    @GetMapping("payments/order/{orderId}")
    public Map<String, Object> getPaymentsByOrder(@PathVariable Long orderId)
    {
        return PS.getPaymentsByOrder(orderId);
    }
}
