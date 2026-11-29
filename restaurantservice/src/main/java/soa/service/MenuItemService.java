package soa.service;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.springframework.stereotype.Service;

import soa.model.MenuItem;
import soa.repository.MenuItemRepository;

@Service
public class MenuItemService {

    MenuItemRepository MR;

    public MenuItemService(MenuItemRepository MR)
    {
        this.MR = MR;
    }

    // Get All Menu Items
    public Object getAllMenuItems()
    {
        Map<String, Object> response = new HashMap<>();

        try
        {
            List<MenuItem> menuItems = MR.findAll();

            response.put("code", 200);
            response.put("menuItems", menuItems);
        }
        catch(Exception e)
        {
            response.put("code", 500);
            response.put("message", e.getMessage());
        }

        return response;
    }
    public Object addMenuItem(MenuItem menuItem)
    {
        Map<String, Object> response = new HashMap<>();

        try
        {
            MenuItem savedMenuItem = MR.save(menuItem);

            response.put("code", 200);
            response.put("menuItem", savedMenuItem);
        }
        catch(Exception e)
        {
            response.put("code", 500);
            response.put("message", e.getMessage());
        }

        return response;
    }

    // Get one menu item (used by the order service to read the real price)
    public Map<String, Object> getMenuItem(Long id)
    {
        Map<String, Object> response = new HashMap<>();
        Optional<MenuItem> menuItem = MR.findById(id);
        if (menuItem.isPresent())
        {
            response.put("code", 200);
            response.put("menuItem", menuItem.get());
        }
        else
        {
            response.put("code", 404);
            response.put("message", "Menu item " + id + " not found");
        }
        return response;
    }

    // Menu of one restaurant
    public Map<String, Object> getMenuByRestaurant(Long restaurantId)
    {
        Map<String, Object> response = new HashMap<>();
        response.put("code", 200);
        response.put("restaurantId", restaurantId);
        response.put("menuItems", MR.findByRestaurantId(restaurantId));
        return response;
    }
}
