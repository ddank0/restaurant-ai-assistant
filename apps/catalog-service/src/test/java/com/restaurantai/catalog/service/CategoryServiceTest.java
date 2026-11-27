package com.restaurantai.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.catalog.domain.CategoryEntity;
import com.restaurantai.catalog.exception.CatalogException;
import com.restaurantai.catalog.repository.CategoryRepository;
import com.restaurantai.catalog.repository.ProductRepository;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class CategoryServiceTest {

  private CategoryRepository categoryRepository;
  private ProductRepository productRepository;
  private CategoryService categoryService;

  @BeforeEach
  void setUp() {
    categoryRepository = mock(CategoryRepository.class);
    productRepository = mock(ProductRepository.class);
    categoryService = new CategoryService(categoryRepository, productRepository);
  }

  @Test
  void shouldBlockDeleteWhenCategoryHasProducts() {
    UUID restaurantId = UUID.randomUUID();
    UUID categoryId = UUID.randomUUID();
    CategoryEntity category =
        new CategoryEntity(categoryId, restaurantId, "Pizzas", "Pizzas tradicionais", true, 1);

    when(categoryRepository.findByIdAndRestaurantId(categoryId, restaurantId))
        .thenReturn(Optional.of(category));
    when(productRepository.existsByCategoryIdAndRestaurantId(categoryId, restaurantId))
        .thenReturn(true);

    assertThatThrownBy(() -> categoryService.delete(restaurantId, categoryId))
        .isInstanceOf(CatalogException.class)
        .satisfies(
            ex -> {
              CatalogException ce = (CatalogException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.CONFLICT);
              assertThat(ce.getCode()).isEqualTo("CATEGORY_HAS_PRODUCTS");
            });

    verify(categoryRepository, never()).delete(category);
  }

  @Test
  void shouldDeleteEmptyCategory() {
    UUID restaurantId = UUID.randomUUID();
    UUID categoryId = UUID.randomUUID();
    CategoryEntity category =
        new CategoryEntity(categoryId, restaurantId, "Sobremesas", null, true, 3);

    when(categoryRepository.findByIdAndRestaurantId(categoryId, restaurantId))
        .thenReturn(Optional.of(category));
    when(productRepository.existsByCategoryIdAndRestaurantId(categoryId, restaurantId))
        .thenReturn(false);

    categoryService.delete(restaurantId, categoryId);

    verify(categoryRepository).delete(category);
  }
}
