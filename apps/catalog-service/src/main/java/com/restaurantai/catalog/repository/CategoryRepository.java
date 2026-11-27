package com.restaurantai.catalog.repository;

import com.restaurantai.catalog.domain.CategoryEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CategoryRepository extends JpaRepository<CategoryEntity, UUID> {
  List<CategoryEntity> findByRestaurantIdOrderBySortOrderAscNameAsc(UUID restaurantId);

  List<CategoryEntity> findByRestaurantIdAndActiveTrueOrderBySortOrderAscNameAsc(UUID restaurantId);

  Optional<CategoryEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}
