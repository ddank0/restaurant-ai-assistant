package com.restaurantai.catalog.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalTime;
import java.util.UUID;

@Entity
@Table(
    name = "restaurant_hours",
    uniqueConstraints = {
      @UniqueConstraint(
          name = "uq_restaurant_hours_weekday",
          columnNames = {"restaurant_id", "weekday"})
    })
public class RestaurantHourEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "weekday", nullable = false)
  private short weekday;

  @Column(name = "opens_at")
  private LocalTime opensAt;

  @Column(name = "closes_at")
  private LocalTime closesAt;

  @Column(name = "closed", nullable = false)
  private boolean closed;

  protected RestaurantHourEntity() {}

  public RestaurantHourEntity(
      UUID id,
      UUID restaurantId,
      short weekday,
      LocalTime opensAt,
      LocalTime closesAt,
      boolean closed) {
    this.id = id;
    this.restaurantId = restaurantId;
    this.weekday = weekday;
    this.opensAt = opensAt;
    this.closesAt = closesAt;
    this.closed = closed;
  }

  @PrePersist
  void prePersist() {
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
  }

  public UUID getId() {
    return id;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public short getWeekday() {
    return weekday;
  }

  public LocalTime getOpensAt() {
    return opensAt;
  }

  public void setOpensAt(LocalTime opensAt) {
    this.opensAt = opensAt;
  }

  public LocalTime getClosesAt() {
    return closesAt;
  }

  public void setClosesAt(LocalTime closesAt) {
    this.closesAt = closesAt;
  }

  public boolean isClosed() {
    return closed;
  }

  public void setClosed(boolean closed) {
    this.closed = closed;
  }
}
