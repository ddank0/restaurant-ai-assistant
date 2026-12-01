package com.restaurantai.notification.repository;

import com.restaurantai.notification.domain.NotificationEntity;
import com.restaurantai.notification.domain.NotificationStatus;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationRepository extends JpaRepository<NotificationEntity, UUID> {

  List<NotificationEntity> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);

  List<NotificationEntity> findByRestaurantIdAndStatusOrderByCreatedAtDesc(
      UUID restaurantId, NotificationStatus status);

  Optional<NotificationEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}
