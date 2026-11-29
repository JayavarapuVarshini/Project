package soa.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import soa.client.MenuItemInfo;
import soa.client.RestaurantClient;
import soa.exception.ServiceUnavailableException;
import soa.model.OrderItems;
import soa.model.Orders;
import soa.repository.OrdersRepository;

@Service
public class OrdersService {

/** Order life cycle. */
public static final List<String> STATUSES =
        List.of("PLACED", "PAID", "PREPARING", "OUT_FOR_DELIVERY", "DELIVERED", "CANCELLED");

OrdersRepository OR;
// calls RESTAURANTSERVICE; null = no menu check (used by simple unit tests)
RestaurantClient restaurantClient;

public OrdersService(OrdersRepository OR)
{
	this.OR=OR;
	this.restaurantClient=null;
}

public OrdersService(OrdersRepository OR, RestaurantClient restaurantClient)
{
	this.OR=OR;
	this.restaurantClient=restaurantClient;
}

@Autowired
public OrdersService(OrdersRepository OR, ObjectProvider<RestaurantClient> restaurantClient)
{
	this(OR, restaurantClient.getIfAvailable());
}

private boolean checkMenu()
{
	return restaurantClient != null && restaurantClient.isEnabled();
}

private static Map<String, Object> error(int code, String message)
{
	Map<String, Object> response = new HashMap<>();
	response.put("code", code);
	response.put("message", message);
	return response;
}

/**
 * Places an order:
 * 1. checks the input (items, quantity, user, restaurant)
 * 2. asks RESTAURANTSERVICE for every menu item: does it exist, is it available,
 *    does it belong to this restaurant, what is the real price
 * 3. calculates the total and saves the order with status PLACED
 */
public Object placeOrder(Orders orders)
{
	Map<String, Object> response=new HashMap<>();
	try
	{
	if (orders.getItems() == null || orders.getItems().isEmpty())
		throw new IllegalArgumentException("Order must contain at least one item");
	if (orders.getUserId() == null)
		return error(400, "userId is required");
	if (orders.getRestaurantId() == null)
		return error(400, "restaurantId is required");

	double total = 0;
	for(OrderItems item:orders.getItems())
	{
		item.setOrders(orders);//set parent reference
		if (item.getQuantity() <= 0)
			return error(400, "Quantity must be at least 1 for item " + item.getItemId());

		if (checkMenu())
		{
			if (item.getItemId() == null)
				return error(400, "itemId is required for every item");
			MenuItemInfo menuItem = restaurantClient.getMenuItem(item.getItemId());
			if (menuItem == null)
				return error(404, "Menu item " + item.getItemId() + " not found");
			if (!menuItem.available())
				return error(400, "Menu item '" + menuItem.name() + "' is not available right now");
			if (menuItem.restaurantId() != null && !menuItem.restaurantId().equals(orders.getRestaurantId()))
				return error(400, "Menu item " + item.getItemId() + " does not belong to restaurant " + orders.getRestaurantId());
			item.setPrice(menuItem.price());
			if (item.getName() == null || item.getName().isBlank())
				item.setName(menuItem.name());
		}
		if (item.getPrice() != null)
			total += item.getPrice() * item.getQuantity();
	}
	orders.setTotalAmount(total);
	orders.setStatus("PLACED");
	OR.save(orders);//Insert
	response.put("code", 200);
	response.put("orderId", orders.getOrderId());
	response.put("status", "order placed successfully");
	response.put("orderStatus", orders.getStatus());
	response.put("totalAmount", total);

}catch(ServiceUnavailableException e)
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
public Object getAllOrders()
{
    Map<String, Object> response = new HashMap<>();

    try
    {
        response.put("code", 200);
        response.put("orders", OR.findAll());
    }
    catch(Exception e)
    {
        response.put("code", 500);
        response.put("message", e.getMessage());
    }

    return response;
}

/** One order (used by PAYMENTSERVICE to check the amount before paying). */
public Map<String, Object> getOrder(Long orderId)
{
    Optional<Orders> order = OR.findById(orderId);
    if (order.isEmpty())
        return error(404, "Order " + orderId + " not found");
    Map<String, Object> response = new HashMap<>();
    response.put("code", 200);
    response.put("order", order.get());
    return response;
}

/** Order history of one customer. */
public Map<String, Object> getOrdersByUser(Long userId)
{
    Map<String, Object> response = new HashMap<>();
    response.put("code", 200);
    response.put("userId", userId);
    response.put("orders", OR.findByUserId(userId));
    return response;
}

/**
 * Order tracking: changes the status (PAID is set by PAYMENTSERVICE after a successful payment).
 * DELIVERED and CANCELLED orders cannot be changed any more.
 */
public Map<String, Object> updateStatus(Long orderId, String newStatus)
{
    String status = newStatus == null ? "" : newStatus.trim().toUpperCase();
    if (!STATUSES.contains(status))
        return error(400, "status must be one of " + STATUSES);

    Optional<Orders> found = OR.findById(orderId);
    if (found.isEmpty())
        return error(404, "Order " + orderId + " not found");

    Orders order = found.get();
    String current = order.getStatus();
    if ("DELIVERED".equals(current) || "CANCELLED".equals(current))
        return error(409, "Order " + orderId + " is already " + current + " and cannot be changed");
    if ("PAID".equals(status) && "PAID".equals(current))
        return error(409, "Order " + orderId + " is already paid");

    order.setStatus(status);
    OR.save(order);

    Map<String, Object> response = new HashMap<>();
    response.put("code", 200);
    response.put("orderId", orderId);
    response.put("previousStatus", current);
    response.put("orderStatus", status);
    response.put("message", "Order status updated");
    return response;
}
}
