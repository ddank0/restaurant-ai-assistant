package com.restaurantai.order.repository;

import com.restaurantai.contracts.OrderStatus;
import com.restaurantai.order.domain.OrderEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface OrderRepository extends JpaRepository<OrderEntity, UUID> {

  Optional<OrderEntity> findByRestaurantIdAndIdempotencyKey(
      UUID restaurantId, String idempotencyKey);

  Optional<OrderEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);

  List<OrderEntity> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);

  List<OrderEntity> findByRestaurantIdAndStatusOrderByCreatedAtDesc(
      UUID restaurantId, OrderStatus status);

  @Query("SELECT MAX(o.orderNumber) FROM OrderEntity o WHERE o.restaurantId = :restaurantId")
  Optional<Integer> findMaxOrderNumberByRestaurantId(@Param("restaurantId") UUID restaurantId);

  @Query(
      value = "SELECT CAST(pg_advisory_xact_lock(hashtext(CAST(:restaurantId AS text))) AS text)",
      nativeQuery = true)
  String acquireRestaurantOrderLock(@Param("restaurantId") UUID restaurantId);
}
