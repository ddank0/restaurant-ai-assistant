package com.restaurantai.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(
    name = "memberships",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uq_memberships_restaurant_user",
          columnNames = {"restaurant_id", "user_id"})
    })
public class MembershipEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "restaurant_id", nullable = false)
  private RestaurantEntity restaurant;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "user_id", nullable = false)
  private UserEntity user;

  @ManyToOne(fetch = FetchType.EAGER, optional = false)
  @JoinColumn(name = "role_id", nullable = false)
  private RoleEntity role;

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  protected MembershipEntity() {}

  public MembershipEntity(
      UUID id, RestaurantEntity restaurant, UserEntity user, RoleEntity role) {
    this.id = id;
    this.restaurant = restaurant;
    this.user = user;
    this.role = role;
  }

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    this.createdAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public RestaurantEntity getRestaurant() {
    return restaurant;
  }

  public UserEntity getUser() {
    return user;
  }

  public RoleEntity getRole() {
    return role;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }
}
