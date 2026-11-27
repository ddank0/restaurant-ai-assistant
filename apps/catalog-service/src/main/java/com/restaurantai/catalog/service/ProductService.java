package com.restaurantai.catalog.service;

import com.restaurantai.catalog.domain.CategoryEntity;
import com.restaurantai.catalog.domain.ProductEntity;
import com.restaurantai.catalog.domain.ProductOptionEntity;
import com.restaurantai.catalog.domain.ProductOptionItemEntity;
import com.restaurantai.catalog.dto.CatalogDtos.CreateOptionItemRequest;
import com.restaurantai.catalog.dto.CatalogDtos.CreateProductOptionRequest;
import com.restaurantai.catalog.dto.CatalogDtos.CreateProductRequest;
import com.restaurantai.catalog.dto.CatalogDtos.ProductOptionItemResponse;
import com.restaurantai.catalog.dto.CatalogDtos.ProductOptionResponse;
import com.restaurantai.catalog.dto.CatalogDtos.ProductResponse;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateAvailabilityRequest;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateProductRequest;
import com.restaurantai.catalog.exception.CatalogException;
import com.restaurantai.catalog.messaging.CatalogEventPublisher;
import com.restaurantai.catalog.repository.CategoryRepository;
import com.restaurantai.catalog.repository.ProductOptionRepository;
import com.restaurantai.catalog.repository.ProductRepository;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ProductService {

  private final ProductRepository productRepository;
  private final CategoryRepository categoryRepository;
  private final ProductOptionRepository productOptionRepository;
  private final CatalogEventPublisher eventPublisher;

  public ProductService(
      ProductRepository productRepository,
      CategoryRepository categoryRepository,
      ProductOptionRepository productOptionRepository,
      CatalogEventPublisher eventPublisher) {
    this.productRepository = productRepository;
    this.categoryRepository = categoryRepository;
    this.productOptionRepository = productOptionRepository;
    this.eventPublisher = eventPublisher;
  }

  @Transactional(readOnly = true)
  public List<ProductResponse> list(UUID restaurantId, UUID categoryId, Boolean available) {
    List<ProductEntity> products =
        categoryId != null
            ? productRepository.findByRestaurantIdAndCategoryIdOrderByNameAsc(
                restaurantId, categoryId)
            : productRepository.findByRestaurantIdOrderByNameAsc(restaurantId);

    if (available != null) {
      products = products.stream().filter(p -> p.isAvailable() == available).toList();
    }

    Map<UUID, List<ProductOptionResponse>> optionsByProduct = loadOptionsByProduct(products, false);
    return products.stream()
        .map(p -> toResponse(p, optionsByProduct.getOrDefault(p.getId(), List.of())))
        .toList();
  }

  @Transactional(readOnly = true)
  public ProductResponse getById(UUID restaurantId, UUID productId) {
    ProductEntity product =
        productRepository
            .findByIdAndRestaurantId(productId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found"));

    List<ProductOptionResponse> options =
        productOptionRepository.findByProductId(productId).stream()
            .map(opt -> toOptionResponse(opt, false))
            .toList();
    return toResponse(product, options);
  }

  @Transactional
  public ProductResponse create(UUID restaurantId, CreateProductRequest request) {
    CategoryEntity category =
        categoryRepository
            .findByIdAndRestaurantId(request.categoryId(), restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND,
                        "CATEGORY_NOT_FOUND",
                        "Category not found for this restaurant"));

    ProductEntity saved =
        productRepository.save(
            new ProductEntity(
                null,
                restaurantId,
                category,
                request.name().trim(),
                request.description(),
                request.imageUrl(),
                request.price(),
                request.available() != null ? request.available() : true));

    return toResponse(saved, List.of());
  }

  @Transactional
  public ProductResponse update(UUID restaurantId, UUID productId, UpdateProductRequest request) {
    ProductEntity product =
        productRepository
            .findByIdAndRestaurantId(productId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found"));

    if (request.categoryId() != null) {
      CategoryEntity category =
          categoryRepository
              .findByIdAndRestaurantId(request.categoryId(), restaurantId)
              .orElseThrow(
                  () ->
                      new CatalogException(
                          HttpStatus.NOT_FOUND,
                          "CATEGORY_NOT_FOUND",
                          "Category not found for this restaurant"));
      product.setCategory(category);
    }
    if (request.name() != null && !request.name().isBlank()) {
      product.setName(request.name().trim());
    }
    if (request.description() != null) {
      product.setDescription(request.description());
    }
    if (request.imageUrl() != null) {
      product.setImageUrl(request.imageUrl());
    }
    if (request.price() != null) {
      product.setPrice(request.price());
    }

    boolean availabilityChanged = false;
    if (request.available() != null && request.available() != product.isAvailable()) {
      product.setAvailable(request.available());
      availabilityChanged = true;
    }

    ProductEntity saved = productRepository.save(product);
    if (availabilityChanged) {
      eventPublisher.publishProductAvailabilityChanged(
          restaurantId, saved.getId(), saved.isAvailable());
    }

    List<ProductOptionResponse> options =
        productOptionRepository.findByProductId(saved.getId()).stream()
            .map(opt -> toOptionResponse(opt, false))
            .toList();
    return toResponse(saved, options);
  }

  @Transactional
  public ProductResponse updateAvailability(
      UUID restaurantId, UUID productId, UpdateAvailabilityRequest request) {
    ProductEntity product =
        productRepository
            .findByIdAndRestaurantId(productId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found"));

    boolean previous = product.isAvailable();
    product.setAvailable(request.available());
    ProductEntity saved = productRepository.save(product);

    if (previous != saved.isAvailable()) {
      eventPublisher.publishProductAvailabilityChanged(
          restaurantId, saved.getId(), saved.isAvailable());
    }

    List<ProductOptionResponse> options =
        productOptionRepository.findByProductId(saved.getId()).stream()
            .map(opt -> toOptionResponse(opt, false))
            .toList();
    return toResponse(saved, options);
  }

  @Transactional
  public void delete(UUID restaurantId, UUID productId) {
    ProductEntity product =
        productRepository
            .findByIdAndRestaurantId(productId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found"));
    productRepository.delete(product);
  }

  @Transactional
  public ProductOptionResponse addOption(
      UUID restaurantId, UUID productId, CreateProductOptionRequest request) {
    ProductEntity product =
        productRepository
            .findByIdAndRestaurantId(productId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "PRODUCT_NOT_FOUND", "Product not found"));

    int minSelections = request.minSelections() != null ? request.minSelections() : 0;
    int maxSelections = request.maxSelections() != null ? request.maxSelections() : 1;
    if (minSelections > maxSelections) {
      throw new CatalogException(
          HttpStatus.BAD_REQUEST,
          "INVALID_OPTION_RANGE",
          "minSelections cannot be greater than maxSelections");
    }

    ProductOptionEntity option =
        new ProductOptionEntity(
            null,
            product,
            request.name().trim(),
            request.required() != null ? request.required() : false,
            minSelections,
            maxSelections);

    for (CreateOptionItemRequest itemReq : request.items()) {
      option
          .getItems()
          .add(
              new ProductOptionItemEntity(
                  null,
                  option,
                  itemReq.name().trim(),
                  itemReq.priceDelta(),
                  itemReq.available() != null ? itemReq.available() : true));
    }

    ProductOptionEntity saved = productOptionRepository.save(option);
    return toOptionResponse(saved, false);
  }

  public Map<UUID, List<ProductOptionResponse>> loadOptionsByProduct(
      List<ProductEntity> products, boolean onlyAvailableItems) {
    if (products.isEmpty()) {
      return Collections.emptyMap();
    }
    List<UUID> productIds = products.stream().map(ProductEntity::getId).toList();
    return productOptionRepository.findByProductIdIn(productIds).stream()
        .collect(
            Collectors.groupingBy(
                opt -> opt.getProduct().getId(),
                Collectors.mapping(
                    opt -> toOptionResponse(opt, onlyAvailableItems), Collectors.toList())));
  }

  public ProductResponse toResponse(ProductEntity entity, List<ProductOptionResponse> options) {
    return new ProductResponse(
        entity.getId(),
        entity.getRestaurantId(),
        entity.getCategory().getId(),
        entity.getCategory().getName(),
        entity.getName(),
        entity.getDescription(),
        entity.getImageUrl(),
        entity.getPrice(),
        entity.isAvailable(),
        options,
        entity.getCreatedAt(),
        entity.getUpdatedAt());
  }

  private ProductOptionResponse toOptionResponse(
      ProductOptionEntity option, boolean onlyAvailableItems) {
    List<ProductOptionItemResponse> items =
        option.getItems().stream()
            .filter(item -> !onlyAvailableItems || item.isAvailable())
            .map(
                item ->
                    new ProductOptionItemResponse(
                        item.getId(), item.getName(), item.getPriceDelta(), item.isAvailable()))
            .toList();

    return new ProductOptionResponse(
        option.getId(),
        option.getName(),
        option.isRequired(),
        option.getMinSelections(),
        option.getMaxSelections(),
        items);
  }
}
