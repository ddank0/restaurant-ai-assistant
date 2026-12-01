package com.restaurantai.notification.repository;

import com.restaurantai.notification.domain.NotificationAttemptEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationAttemptRepository
    extends JpaRepository<NotificationAttemptEntity, UUID> {

  List<NotificationAttemptEntity> findByNotificationIdOrderByAttemptNumberAsc(UUID notificationId);
}
