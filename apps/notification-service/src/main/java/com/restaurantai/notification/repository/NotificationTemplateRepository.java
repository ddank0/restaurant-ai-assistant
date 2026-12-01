package com.restaurantai.notification.repository;

import com.restaurantai.notification.domain.NotificationTemplateEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface NotificationTemplateRepository
    extends JpaRepository<NotificationTemplateEntity, UUID> {

  Optional<NotificationTemplateEntity> findByName(String name);

  List<NotificationTemplateEntity> findAllByOrderByNameAsc();
}
