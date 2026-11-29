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
import soa.model.MenuItem;
import soa.service.MenuItemService;

@RestController
@RequestMapping("api")
public class MenuItemController {

    MenuItemService MS;

    public MenuItemController(MenuItemService MS)
    {
        this.MS = MS;
    }

    @GetMapping("menuitems")
    public Object getAllMenuItems()
    {
        return MS.getAllMenuItems();
    }
    @PostMapping("menuitems")
    public Object addMenuItem(@Valid @RequestBody MenuItem M)
    {
        return MS.addMenuItem(M);
    }

    // GET /api/menuitems/{id} -> 200 with the item, 404 if it does not exist
    @GetMapping("menuitems/{id}")
    public ResponseEntity<Map<String, Object>> getMenuItem(@PathVariable Long id)
    {
        Map<String, Object> response = MS.getMenuItem(id);
        return ResponseEntity.status((Integer) response.get("code")).body(response);
    }

    // GET /api/restaurants/{id}/menu -> all menu items of one restaurant
    @GetMapping("restaurants/{id}/menu")
    public Map<String, Object> getMenu(@PathVariable Long id)
    {
        return MS.getMenuByRestaurant(id);
    }
}
