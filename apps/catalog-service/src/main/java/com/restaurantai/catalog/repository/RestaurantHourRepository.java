package com.restaurantai.catalog.repository;

import com.restaurantai.catalog.domain.RestaurantHourEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RestaurantHourRepository extends JpaRepository<RestaurantHourEntity, UUID> {
  List<RestaurantHourEntity> findByRestaurantIdOrderByWeekdayAsc(UUID restaurantId);

  Optional<RestaurantHourEntity> findByRestaurantIdAndWeekday(UUID restaurantId, short weekday);
}
