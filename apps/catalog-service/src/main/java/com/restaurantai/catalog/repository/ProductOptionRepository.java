package com.restaurantai.catalog.repository;

import com.restaurantai.catalog.domain.ProductOptionEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProductOptionRepository extends JpaRepository<ProductOptionEntity, UUID> {
  @EntityGraph(attributePaths = {"items"})
  List<ProductOptionEntity> findByProductId(UUID productId);

  @EntityGraph(attributePaths = {"items"})
  List<ProductOptionEntity> findByProductIdIn(List<UUID> productIds);
}
