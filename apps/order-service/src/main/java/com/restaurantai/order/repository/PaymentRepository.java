package com.restaurantai.order.repository;

import com.restaurantai.order.domain.PaymentEntity;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PaymentRepository extends JpaRepository<PaymentEntity, UUID> {

  List<PaymentEntity> findByOrderIdOrderByCreatedAtAsc(UUID orderId);

  List<PaymentEntity> findByOrderIdInOrderByCreatedAtAsc(Collection<UUID> orderIds);
}
