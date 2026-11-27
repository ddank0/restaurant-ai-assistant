package com.restaurantai.order.repository;

import com.restaurantai.order.domain.OrderStatusHistoryEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OrderStatusHistoryRepository
    extends JpaRepository<OrderStatusHistoryEntity, UUID> {

  List<OrderStatusHistoryEntity> findByOrderIdOrderByCreatedAtAsc(UUID orderId);

  List<OrderStatusHistoryEntity> findByOrderIdInOrderByCreatedAtAsc(Collection<UUID> orderIds);
}
