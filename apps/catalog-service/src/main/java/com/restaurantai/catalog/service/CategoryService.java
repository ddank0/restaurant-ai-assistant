package com.restaurantai.catalog.service;

import com.restaurantai.catalog.domain.CategoryEntity;
import com.restaurantai.catalog.dto.CatalogDtos.CategoryResponse;
import com.restaurantai.catalog.dto.CatalogDtos.CreateCategoryRequest;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateCategoryRequest;
import com.restaurantai.catalog.exception.CatalogException;
import com.restaurantai.catalog.repository.CategoryRepository;
import com.restaurantai.catalog.repository.ProductRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CategoryService {

  private final CategoryRepository categoryRepository;
  private final ProductRepository productRepository;

  public CategoryService(
      CategoryRepository categoryRepository, ProductRepository productRepository) {
    this.categoryRepository = categoryRepository;
    this.productRepository = productRepository;
  }

  @Transactional(readOnly = true)
  public List<CategoryResponse> list(UUID restaurantId) {
    return categoryRepository.findByRestaurantIdOrderBySortOrderAscNameAsc(restaurantId).stream()
        .map(this::toResponse)
        .toList();
  }

  @Transactional
  public CategoryResponse create(UUID restaurantId, CreateCategoryRequest request) {
    CategoryEntity saved =
        categoryRepository.save(
            new CategoryEntity(
                null,
                restaurantId,
                request.name().trim(),
                request.description(),
                request.active() != null ? request.active() : true,
                request.sortOrder() != null ? request.sortOrder() : 0));
    return toResponse(saved);
  }

  @Transactional
  public CategoryResponse update(UUID restaurantId, UUID categoryId, UpdateCategoryRequest request) {
    CategoryEntity category =
        categoryRepository
            .findByIdAndRestaurantId(categoryId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found"));

    if (request.name() != null && !request.name().isBlank()) {
      category.setName(request.name().trim());
    }
    if (request.description() != null) {
      category.setDescription(request.description());
    }
    if (request.active() != null) {
      category.setActive(request.active());
    }
    if (request.sortOrder() != null) {
      category.setSortOrder(request.sortOrder());
    }

    return toResponse(categoryRepository.save(category));
  }

  @Transactional
  public void delete(UUID restaurantId, UUID categoryId) {
    CategoryEntity category =
        categoryRepository
            .findByIdAndRestaurantId(categoryId, restaurantId)
            .orElseThrow(
                () ->
                    new CatalogException(
                        HttpStatus.NOT_FOUND, "CATEGORY_NOT_FOUND", "Category not found"));

    if (productRepository.existsByCategoryIdAndRestaurantId(categoryId, restaurantId)) {
      throw new CatalogException(
          HttpStatus.CONFLICT,
          "CATEGORY_HAS_PRODUCTS",
          "Cannot delete category with existing products");
    }

    categoryRepository.delete(category);
  }

  private CategoryResponse toResponse(CategoryEntity entity) {
    return new CategoryResponse(
        entity.getId(),
        entity.getRestaurantId(),
        entity.getName(),
        entity.getDescription(),
        entity.isActive(),
        entity.getSortOrder(),
        entity.getCreatedAt(),
        entity.getUpdatedAt());
  }
}
