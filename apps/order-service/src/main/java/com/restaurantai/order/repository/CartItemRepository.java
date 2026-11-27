package com.restaurantai.order.repository;

import com.restaurantai.order.domain.CartItemEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CartItemRepository extends JpaRepository<CartItemEntity, UUID> {

  List<CartItemEntity> findByCartId(UUID cartId);

  Optional<CartItemEntity> findByIdAndCartId(UUID id, UUID cartId);
}
