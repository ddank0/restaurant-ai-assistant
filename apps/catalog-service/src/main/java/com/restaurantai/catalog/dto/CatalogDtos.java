package com.restaurantai.catalog.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public final class CatalogDtos {

  private CatalogDtos() {}

  public record CreateCategoryRequest(
      @NotBlank @Size(min = 2, max = 120) String name,
      String description,
      Boolean active,
      Integer sortOrder) {}

  public record UpdateCategoryRequest(
      @Size(min = 2, max = 120) String name,
      String description,
      Boolean active,
      Integer sortOrder) {}

  public record CategoryResponse(
      UUID id,
      UUID restaurantId,
      String name,
      String description,
      boolean active,
      int sortOrder,
      Instant createdAt,
      Instant updatedAt) {}

  public record CreateProductRequest(
      @NotNull UUID categoryId,
      @NotBlank @Size(min = 2, max = 150) String name,
      String description,
      @Size(max = 500) String imageUrl,
      @NotNull @DecimalMin("0.00") BigDecimal price,
      Boolean available) {}

  public record UpdateProductRequest(
      UUID categoryId,
      @Size(min = 2, max = 150) String name,
      String description,
      @Size(max = 500) String imageUrl,
      @DecimalMin("0.00") BigDecimal price,
      Boolean available) {}

  public record UpdateAvailabilityRequest(@NotNull Boolean available) {}

  public record CreateOptionItemRequest(
      @NotBlank @Size(min = 1, max = 120) String name,
      @NotNull @DecimalMin("0.00") BigDecimal priceDelta,
      Boolean available) {}

  public record CreateProductOptionRequest(
      @NotBlank @Size(min = 2, max = 120) String name,
      Boolean required,
      @Min(0) Integer minSelections,
      @Min(1) Integer maxSelections,
      @NotEmpty @Valid List<CreateOptionItemRequest> items) {}

  public record ProductOptionItemResponse(
      UUID id, String name, BigDecimal priceDelta, boolean available) {}

  public record ProductOptionResponse(
      UUID id,
      String name,
      boolean required,
      int minSelections,
      int maxSelections,
      List<ProductOptionItemResponse> items) {}

  public record ProductResponse(
      UUID id,
      UUID restaurantId,
      UUID categoryId,
      String categoryName,
      String name,
      String description,
      String imageUrl,
      BigDecimal price,
      boolean available,
      List<ProductOptionResponse> options,
      Instant createdAt,
      Instant updatedAt) {}

  public record RestaurantHourItemRequest(
      @NotNull @Min(0) @Max(6) Short weekday,
      LocalTime opensAt,
      LocalTime closesAt,
      @NotNull Boolean closed) {}

  public record UpdateRestaurantHoursRequest(
      @NotEmpty @Valid List<RestaurantHourItemRequest> hours) {}

  public record RestaurantHourResponse(
      UUID id, short weekday, LocalTime opensAt, LocalTime closesAt, boolean closed) {}

  public record CreateDeliveryZoneRequest(
      @NotBlank @Size(min = 2, max = 120) String name,
      @NotNull @DecimalMin("0.00") BigDecimal fee,
      Boolean active,
      Map<String, Object> coverage) {}

  public record UpdateDeliveryZoneRequest(
      @Size(min = 2, max = 120) String name,
      @DecimalMin("0.00") BigDecimal fee,
      Boolean active,
      Map<String, Object> coverage) {}

  public record DeliveryZoneResponse(
      UUID id,
      UUID restaurantId,
      String name,
      BigDecimal fee,
      boolean active,
      Map<String, Object> coverage) {}

  public record PublicCategoryResponse(
      UUID id, String name, String description, int sortOrder, List<ProductResponse> products) {}

  public record PublicCatalogResponse(
      UUID restaurantId,
      List<PublicCategoryResponse> categories,
      List<RestaurantHourResponse> hours,
      List<DeliveryZoneResponse> deliveryZones) {}
}
