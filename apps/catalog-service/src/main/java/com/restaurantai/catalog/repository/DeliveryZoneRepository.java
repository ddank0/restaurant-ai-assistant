package com.restaurantai.catalog.repository;

import com.restaurantai.catalog.domain.DeliveryZoneEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DeliveryZoneRepository extends JpaRepository<DeliveryZoneEntity, UUID> {
  List<DeliveryZoneEntity> findByRestaurantIdOrderByNameAsc(UUID restaurantId);

  List<DeliveryZoneEntity> findByRestaurantIdAndActiveTrueOrderByNameAsc(UUID restaurantId);

  Optional<DeliveryZoneEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}
