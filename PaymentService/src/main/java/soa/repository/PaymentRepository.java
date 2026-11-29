package soa.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import soa.model.Payment;

public interface PaymentRepository extends JpaRepository<Payment, Long> {

    // stops paying the same order twice
    boolean existsByOrderIdAndStatus(Long orderId, String status);

    List<Payment> findByOrderId(Long orderId);

}