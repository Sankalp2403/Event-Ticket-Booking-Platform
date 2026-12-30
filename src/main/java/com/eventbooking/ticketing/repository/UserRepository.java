package com.eventbooking.ticketing.repository;

import com.eventbooking.ticketing.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserRepository extends JpaRepository<User, Long> {

    // Used by CustomUserDetailsService for authentication
    Optional<User> findByEmail(String email);

    // Used during registration to check if email already exists
    boolean existsByEmail(String email);
}