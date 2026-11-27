package com.restaurantai.conversation.repository;

import com.restaurantai.conversation.domain.CustomerAddressEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CustomerAddressRepository extends JpaRepository<CustomerAddressEntity, UUID> {
  List<CustomerAddressEntity> findByCustomerId(UUID customerId);
}
