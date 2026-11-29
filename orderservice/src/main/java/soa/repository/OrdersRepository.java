package soa.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import soa.model.Orders;

public interface OrdersRepository extends JpaRepository<Orders, Long> {

    // order history of one customer
    List<Orders> findByUserId(Long userId);

}
