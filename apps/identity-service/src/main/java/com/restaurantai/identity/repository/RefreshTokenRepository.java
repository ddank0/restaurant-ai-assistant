package com.restaurantai.identity.repository;

import com.restaurantai.identity.domain.RefreshTokenEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefreshTokenRepository extends JpaRepository<RefreshTokenEntity, UUID> {

  @EntityGraph(attributePaths = {"user"})
  Optional<RefreshTokenEntity> findByTokenHash(String tokenHash);
}
