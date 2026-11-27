package com.restaurantai.order.repository;

import com.restaurantai.order.domain.OrderItemEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderItemRepository extends JpaRepository<OrderItemEntity, UUID> {

  @EntityGraph(attributePaths = "options")
  List<OrderItemEntity> findByOrderId(UUID orderId);

  @EntityGraph(attributePaths = "options")
  List<OrderItemEntity> findByOrderIdIn(Collection<UUID> orderIds);
}
