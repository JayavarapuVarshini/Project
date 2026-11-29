package soa.controller;

import java.util.Map;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.Valid;
import soa.model.Restaurant;
import soa.service.RestaurantService;

@RestController
@RequestMapping("api")
public class RestaurantController {
RestaurantService RS;
	
	public RestaurantController(RestaurantService RS)
	{
		this.RS = RS;
	}
	
	@GetMapping("restaurants")
	public Object restaurants()
	{
		return RS.getAllRestaurants();
	}
	@PostMapping("restaurants")
	public Object addRestaurant(@Valid @RequestBody Restaurant R)
	{
	    return RS.addRestaurant(R);
	}
	@PutMapping("restaurants/{id}")
	public Object updateRestaurant(
	        @PathVariable Long id,
	        @Valid @RequestBody Restaurant R)
	{
	    return RS.updateRestaurant(id, R);
	}
	@DeleteMapping("restaurants/{id}")
	public Object deleteRestaurant(@PathVariable Long id)
	{
	    return RS.deleteRestaurant(id);
	}
	// GET /api/restaurants/{id} -> 200 with the restaurant, 404 if it does not exist
	@GetMapping("restaurants/{id}")
	public ResponseEntity<Map<String, Object>> getRestaurant(@PathVariable Long id)
	{
	    Map<String, Object> response = RS.getRestaurant(id);
	    return ResponseEntity.status((Integer) response.get("code")).body(response);
	}
}
