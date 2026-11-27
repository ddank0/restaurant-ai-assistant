package com.restaurantai.catalog.repository;

import com.restaurantai.catalog.domain.ProductEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductRepository extends JpaRepository<ProductEntity, UUID> {

  @EntityGraph(attributePaths = {"category"})
  List<ProductEntity> findByRestaurantIdOrderByNameAsc(UUID restaurantId);

  @EntityGraph(attributePaths = {"category"})
  List<ProductEntity> findByRestaurantIdAndCategoryIdOrderByNameAsc(
      UUID restaurantId, UUID categoryId);

  @EntityGraph(attributePaths = {"category"})
  List<ProductEntity> findByRestaurantIdAndAvailableTrueOrderByNameAsc(UUID restaurantId);

  @EntityGraph(attributePaths = {"category"})
  Optional<ProductEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);

  boolean existsByCategoryIdAndRestaurantId(UUID categoryId, UUID restaurantId);
}
