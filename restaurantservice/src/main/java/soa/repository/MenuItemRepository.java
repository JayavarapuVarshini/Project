package soa.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import soa.model.MenuItem;

public interface MenuItemRepository extends JpaRepository<MenuItem, Long> {

    // all menu items of one restaurant (used for GET /api/restaurants/{id}/menu)
    List<MenuItem> findByRestaurantId(Long restaurantId);

}
