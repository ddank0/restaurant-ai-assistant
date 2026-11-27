package com.restaurantai.identity.domain;

import com.restaurantai.contracts.RoleName;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "roles")
public class RoleEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Enumerated(EnumType.STRING)
  @Column(name = "name", nullable = false, unique = true, length = 50)
  private RoleName name;

  protected RoleEntity() {}

  public RoleEntity(UUID id, RoleName name) {
    this.id = id;
    this.name = name;
  }

  public UUID getId() {
    return id;
  }

  public RoleName getName() {
    return name;
  }
}
