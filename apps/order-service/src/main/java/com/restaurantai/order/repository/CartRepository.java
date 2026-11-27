package com.restaurantai.order.repository;

import com.restaurantai.order.domain.CartEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartRepository extends JpaRepository<CartEntity, UUID> {}
