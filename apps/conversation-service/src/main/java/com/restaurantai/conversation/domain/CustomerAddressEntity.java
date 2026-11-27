package com.restaurantai.conversation.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.util.UUID;

@Entity
@Table(name = "customer_addresses")
public class CustomerAddressEntity {

  @Id
  @Column(name = "id", nullable = false, updatable = false)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "customer_id", nullable = false, updatable = false)
  private CustomerEntity customer;

  @Column(name = "street", nullable = false, length = 200)
  private String street;

  @Column(name = "number", nullable = false, length = 30)
  private String number;

  @Column(name = "complement", length = 120)
  private String complement;

  @Column(name = "district", length = 120)
  private String district;

  @Column(name = "city", nullable = false, length = 120)
  private String city;

  @Column(name = "state", nullable = false, length = 50)
  private String state;

  @Column(name = "postal_code", nullable = false, length = 20)
  private String postalCode;

  protected CustomerAddressEntity() {}

  public CustomerAddressEntity(
      UUID id,
      CustomerEntity customer,
      String street,
      String number,
      String complement,
      String district,
      String city,
      String state,
      String postalCode) {
    this.id = id != null ? id : UUID.randomUUID();
    this.customer = customer;
    this.street = street;
    this.number = number;
    this.complement = complement;
    this.district = district;
    this.city = city;
    this.state = state;
    this.postalCode = postalCode;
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

  public CustomerEntity getCustomer() {
    return customer;
  }

  public String getStreet() {
    return street;
  }

  public String getNumber() {
    return number;
  }

  public String getComplement() {
    return complement;
  }

  public String getDistrict() {
    return district;
  }

  public String getCity() {
    return city;
  }

  public String getState() {
    return state;
  }

  public String getPostalCode() {
    return postalCode;
  }
}
