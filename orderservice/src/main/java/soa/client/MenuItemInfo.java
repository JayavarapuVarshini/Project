package soa.client;

/** The parts of a restaurant menu item that the order service needs. */
public record MenuItemInfo(Long id, String name, double price, Long restaurantId, boolean available) {
}
