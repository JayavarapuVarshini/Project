package soa.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import soa.model.Orders;
import soa.service.OrdersService;

@RestController
@RequestMapping("api")
public class OrdersController {
OrdersService OS;
public OrdersController(OrdersService OS)
{
	this.OS=OS;
}

/** Uses the "code" of the service response as the real HTTP status (200, 400, 404, 409, 503 ...). */
private static ResponseEntity<Object> respond(Object result)
{
	int code = 200;
	if (result instanceof Map<?, ?> map && map.get("code") instanceof Integer status)
		code = status;
	return ResponseEntity.status(code).body(result);
}

@PostMapping("orders")
public ResponseEntity<Object> orders(@RequestBody Orders orders)
{
	return respond(OS.placeOrder(orders));
}
@GetMapping("orders")
public Object getAllOrders()
{
    return OS.getAllOrders();
}

// GET /api/orders/{id} -> one order with items, total and status
@GetMapping("orders/{id}")
public ResponseEntity<Object> getOrder(@PathVariable Long id)
{
	return respond(OS.getOrder(id));
}

// GET /api/orders/user/{userId} -> order history of one customer
@GetMapping("orders/user/{userId}")
public ResponseEntity<Object> getOrdersByUser(@PathVariable Long userId)
{
	return respond(OS.getOrdersByUser(userId));
}

// PUT /api/orders/{id}/status  {"status":"PAID"} -> order tracking
@PutMapping("orders/{id}/status")
public ResponseEntity<Object> updateStatus(@PathVariable Long id, @RequestBody Map<String, String> body)
{
	return respond(OS.updateStatus(id, body.get("status")));
}
}
