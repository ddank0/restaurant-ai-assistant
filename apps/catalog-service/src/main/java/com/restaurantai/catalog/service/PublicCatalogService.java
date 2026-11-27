package com.restaurantai.catalog.service;

import com.restaurantai.catalog.domain.CategoryEntity;
import com.restaurantai.catalog.domain.ProductEntity;
import com.restaurantai.catalog.dto.CatalogDtos.DeliveryZoneResponse;
import com.restaurantai.catalog.dto.CatalogDtos.ProductOptionResponse;
import com.restaurantai.catalog.dto.CatalogDtos.ProductResponse;
import com.restaurantai.catalog.dto.CatalogDtos.PublicCatalogResponse;
import com.restaurantai.catalog.dto.CatalogDtos.PublicCategoryResponse;
import com.restaurantai.catalog.dto.CatalogDtos.RestaurantHourResponse;
import com.restaurantai.catalog.repository.CategoryRepository;
import com.restaurantai.catalog.repository.DeliveryZoneRepository;
import com.restaurantai.catalog.repository.ProductRepository;
import com.restaurantai.catalog.repository.RestaurantHourRepository;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PublicCatalogService {

  private final CategoryRepository categoryRepository;
  private final ProductRepository productRepository;
  private final RestaurantHourRepository hourRepository;
  private final DeliveryZoneRepository zoneRepository;
  private final ProductService productService;
  private final OperationsCatalogService operationsService;

  public PublicCatalogService(
      CategoryRepository categoryRepository,
      ProductRepository productRepository,
      RestaurantHourRepository hourRepository,
      DeliveryZoneRepository zoneRepository,
      ProductService productService,
      OperationsCatalogService operationsService) {
    this.categoryRepository = categoryRepository;
    this.productRepository = productRepository;
    this.hourRepository = hourRepository;
    this.zoneRepository = zoneRepository;
    this.productService = productService;
    this.operationsService = operationsService;
  }

  @Transactional(readOnly = true)
  public PublicCatalogResponse getPublicCatalog(UUID restaurantId) {
    List<CategoryEntity> activeCategories =
        categoryRepository.findByRestaurantIdAndActiveTrueOrderBySortOrderAscNameAsc(restaurantId);
    List<ProductEntity> availableProducts =
        productRepository.findByRestaurantIdAndAvailableTrueOrderByNameAsc(restaurantId);

    Map<UUID, List<ProductOptionResponse>> optionsByProduct =
        productService.loadOptionsByProduct(availableProducts, true);

    Map<UUID, List<ProductResponse>> productsByCategory =
        availableProducts.stream()
            .collect(
                Collectors.groupingBy(
                    p -> p.getCategory().getId(),
                    Collectors.mapping(
                        p ->
                            productService.toResponse(
                                p, optionsByProduct.getOrDefault(p.getId(), List.of())),
                        Collectors.toList())));

    List<PublicCategoryResponse> categories =
        activeCategories.stream()
            .map(
                cat ->
                    new PublicCategoryResponse(
                        cat.getId(),
                        cat.getName(),
                        cat.getDescription(),
                        cat.getSortOrder(),
                        productsByCategory.getOrDefault(cat.getId(), List.of())))
            .toList();

    List<RestaurantHourResponse> hours =
        hourRepository.findByRestaurantIdOrderByWeekdayAsc(restaurantId).stream()
            .map(operationsService::toHourResponse)
            .toList();

    List<DeliveryZoneResponse> deliveryZones =
        zoneRepository.findByRestaurantIdAndActiveTrueOrderByNameAsc(restaurantId).stream()
            .map(operationsService::toZoneResponse)
            .toList();

    return new PublicCatalogResponse(restaurantId, categories, hours, deliveryZones);
  }
}
