package com.restaurantai.conversation.repository;

import com.restaurantai.conversation.domain.CustomerEntity;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerRepository extends JpaRepository<CustomerEntity, UUID> {
  List<CustomerEntity> findByRestaurantIdOrderByCreatedAtDesc(UUID restaurantId);

  Optional<CustomerEntity> findByIdAndRestaurantId(UUID id, UUID restaurantId);
}
