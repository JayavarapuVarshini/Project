package soa.repository;

import org.springframework.data.jpa.repository.JpaRepository;

import soa.model.User;

public interface UserRepository extends JpaRepository<User, Long> {

    User findByUsername(String username);
}