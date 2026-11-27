package com.restaurantai.identity.repository;

import com.restaurantai.contracts.RoleName;
import com.restaurantai.identity.domain.RoleEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RoleRepository extends JpaRepository<RoleEntity, UUID> {
  Optional<RoleEntity> findByName(RoleName name);
}
