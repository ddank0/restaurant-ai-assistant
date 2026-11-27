package com.restaurantai.order.domain;

import com.restaurantai.contracts.OrderStatus;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "orders")
public class OrderEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @Column(name = "restaurant_id", nullable = false, updatable = false)
  private UUID restaurantId;

  @Column(name = "customer_id", nullable = false, updatable = false)
  private UUID customerId;

  @Column(name = "conversation_id")
  private UUID conversationId;

  @Column(name = "order_number", nullable = false, updatable = false)
  private int orderNumber;

  @Enumerated(EnumType.STRING)
  @Column(name = "status", nullable = false, length = 30)
  private OrderStatus status;

  @Enumerated(EnumType.STRING)
  @Column(name = "delivery_type", nullable = false, length = 20)
  private DeliveryType deliveryType;

  @Column(name = "subtotal", nullable = false, precision = 12, scale = 2)
  private BigDecimal subtotal;

  @Column(name = "delivery_fee", nullable = false, precision = 12, scale = 2)
  private BigDecimal deliveryFee;

  @Column(name = "total", nullable = false, precision = 12, scale = 2)
  private BigDecimal total;

  @Enumerated(EnumType.STRING)
  @Column(name = "payment_method", nullable = false, length = 30)
  private PaymentMethod paymentMethod;

  @Enumerated(EnumType.STRING)
  @Column(name = "payment_status", nullable = false, length = 30)
  private PaymentStatus paymentStatus;

  @JdbcTypeCode(SqlTypes.JSON)
  @Column(name = "delivery_address_snapshot", columnDefinition = "jsonb")
  private Map<String, Object> deliveryAddressSnapshot;

  @Column(name = "notes", columnDefinition = "text")
  private String notes;

  @Column(name = "idempotency_key", nullable = false, updatable = false, length = 120)
  private String idempotencyKey;

  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true)
  private List<OrderItemEntity> items = new ArrayList<>();

  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  protected OrderEntity() {}

  public OrderEntity(
      UUID id,
      UUID restaurantId,
      UUID customerId,
      UUID conversationId,
      int orderNumber,
      OrderStatus status,
      DeliveryType deliveryType,
      BigDecimal subtotal,
      BigDecimal deliveryFee,
      BigDecimal total,
      PaymentMethod paymentMethod,
      PaymentStatus paymentStatus,
      Map<String, Object> deliveryAddressSnapshot,
      String notes,
      String idempotencyKey) {
    this.id = id;
    this.restaurantId = restaurantId;
    this.customerId = customerId;
    this.conversationId = conversationId;
    this.orderNumber = orderNumber;
    this.status = status;
    this.deliveryType = deliveryType;
    this.subtotal = subtotal;
    this.deliveryFee = deliveryFee;
    this.total = total;
    this.paymentMethod = paymentMethod;
    this.paymentStatus = paymentStatus;
    this.deliveryAddressSnapshot = deliveryAddressSnapshot;
    this.notes = notes;
    this.idempotencyKey = idempotencyKey;
  }

  @PrePersist
  void prePersist() {
    Instant now = Instant.now();
    if (this.id == null) {
      this.id = UUID.randomUUID();
    }
    if (this.createdAt == null) {
      this.createdAt = now;
    }
    this.updatedAt = now;
  }

  @PreUpdate
  void preUpdate() {
    this.updatedAt = Instant.now();
  }

  public UUID getId() {
    return id;
  }

  public UUID getRestaurantId() {
    return restaurantId;
  }

  public UUID getCustomerId() {
    return customerId;
  }

  public UUID getConversationId() {
    return conversationId;
  }

  public int getOrderNumber() {
    return orderNumber;
  }

  public OrderStatus getStatus() {
    return status;
  }

  public void setStatus(OrderStatus status) {
    this.status = status;
  }

  public DeliveryType getDeliveryType() {
    return deliveryType;
  }

  public BigDecimal getSubtotal() {
    return subtotal;
  }

  public BigDecimal getDeliveryFee() {
    return deliveryFee;
  }

  public BigDecimal getTotal() {
    return total;
  }

  public PaymentMethod getPaymentMethod() {
    return paymentMethod;
  }

  public PaymentStatus getPaymentStatus() {
    return paymentStatus;
  }

  public void setPaymentStatus(PaymentStatus paymentStatus) {
    this.paymentStatus = paymentStatus;
  }

  public Map<String, Object> getDeliveryAddressSnapshot() {
    return deliveryAddressSnapshot;
  }

  public String getNotes() {
    return notes;
  }

  public String getIdempotencyKey() {
    return idempotencyKey;
  }

  public List<OrderItemEntity> getItems() {
    return items;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }
}
