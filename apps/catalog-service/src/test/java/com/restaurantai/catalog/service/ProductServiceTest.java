package com.restaurantai.catalog.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.restaurantai.catalog.domain.CategoryEntity;
import com.restaurantai.catalog.domain.ProductEntity;
import com.restaurantai.catalog.dto.CatalogDtos.CreateOptionItemRequest;
import com.restaurantai.catalog.dto.CatalogDtos.CreateProductOptionRequest;
import com.restaurantai.catalog.dto.CatalogDtos.CreateProductRequest;
import com.restaurantai.catalog.dto.CatalogDtos.ProductResponse;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateAvailabilityRequest;
import com.restaurantai.catalog.exception.CatalogException;
import com.restaurantai.catalog.messaging.CatalogEventPublisher;
import com.restaurantai.catalog.repository.CategoryRepository;
import com.restaurantai.catalog.repository.ProductOptionRepository;
import com.restaurantai.catalog.repository.ProductRepository;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

class ProductServiceTest {

  private ProductRepository productRepository;
  private CategoryRepository categoryRepository;
  private ProductOptionRepository productOptionRepository;
  private CatalogEventPublisher eventPublisher;
  private ProductService productService;

  @BeforeEach
  void setUp() {
    productRepository = mock(ProductRepository.class);
    categoryRepository = mock(CategoryRepository.class);
    productOptionRepository = mock(ProductOptionRepository.class);
    eventPublisher = mock(CatalogEventPublisher.class);
    productService =
        new ProductService(
            productRepository, categoryRepository, productOptionRepository, eventPublisher);
  }

  @Test
  void shouldCreateProductSuccessfully() {
    UUID restaurantId = UUID.randomUUID();
    UUID categoryId = UUID.randomUUID();
    CategoryEntity category =
        new CategoryEntity(categoryId, restaurantId, "Pizzas", "Pizzas artesanais", true, 1);

    when(categoryRepository.findByIdAndRestaurantId(categoryId, restaurantId))
        .thenReturn(Optional.of(category));
    when(productRepository.save(any(ProductEntity.class)))
        .thenAnswer(
            inv -> {
              ProductEntity p = inv.getArgument(0);
              return new ProductEntity(
                  UUID.randomUUID(),
                  p.getRestaurantId(),
                  p.getCategory(),
                  p.getName(),
                  p.getDescription(),
                  p.getImageUrl(),
                  p.getPrice(),
                  p.isAvailable());
            });

    ProductResponse response =
        productService.create(
            restaurantId,
            new CreateProductRequest(
                categoryId,
                "  Pizza Calabresa  ",
                "Calabresa com cebola",
                "https://cdn.example.com/calabresa.jpg",
                new BigDecimal("49.90"),
                null));

    assertThat(response.id()).isNotNull();
    assertThat(response.restaurantId()).isEqualTo(restaurantId);
    assertThat(response.categoryId()).isEqualTo(categoryId);
    assertThat(response.categoryName()).isEqualTo("Pizzas");
    assertThat(response.name()).isEqualTo("Pizza Calabresa");
    assertThat(response.price()).isEqualByComparingTo("49.90");
    assertThat(response.available()).isTrue();
  }

  @Test
  void shouldRejectOptionWhenMinSelectionsExceedsMaxSelections() {
    UUID restaurantId = UUID.randomUUID();
    UUID productId = UUID.randomUUID();
    CategoryEntity category =
        new CategoryEntity(UUID.randomUUID(), restaurantId, "Pizzas", null, true, 0);
    ProductEntity product =
        new ProductEntity(
            productId,
            restaurantId,
            category,
            "Pizza Margherita",
            null,
            null,
            new BigDecimal("45.00"),
            true);

    when(productRepository.findByIdAndRestaurantId(productId, restaurantId))
        .thenReturn(Optional.of(product));

    CreateProductOptionRequest request =
        new CreateProductOptionRequest(
            "Borda",
            true,
            3,
            1,
            List.of(new CreateOptionItemRequest("Catupiry", new BigDecimal("8.00"), true)));

    assertThatThrownBy(() -> productService.addOption(restaurantId, productId, request))
        .isInstanceOf(CatalogException.class)
        .satisfies(
            ex -> {
              CatalogException ce = (CatalogException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
              assertThat(ce.getCode()).isEqualTo("INVALID_OPTION_RANGE");
            });
  }

  @Test
  void shouldUpdateAvailabilityAndPublishEvent() {
    UUID restaurantId = UUID.randomUUID();
    UUID productId = UUID.randomUUID();
    CategoryEntity category =
        new CategoryEntity(UUID.randomUUID(), restaurantId, "Bebidas", null, true, 2);
    ProductEntity product =
        new ProductEntity(
            productId,
            restaurantId,
            category,
            "Refrigerante Lata",
            null,
            null,
            new BigDecimal("7.50"),
            true);

    when(productRepository.findByIdAndRestaurantId(productId, restaurantId))
        .thenReturn(Optional.of(product));
    when(productRepository.save(any(ProductEntity.class))).thenAnswer(inv -> inv.getArgument(0));
    when(productOptionRepository.findByProductId(productId)).thenReturn(List.of());

    ProductResponse response =
        productService.updateAvailability(
            restaurantId, productId, new UpdateAvailabilityRequest(false));

    assertThat(response.available()).isFalse();
    verify(eventPublisher).publishProductAvailabilityChanged(restaurantId, productId, false);
  }

  @Test
  void shouldReturnNotFoundForProductFromAnotherTenant() {
    UUID otherTenantId = UUID.randomUUID();
    UUID productId = UUID.randomUUID();

    when(productRepository.findByIdAndRestaurantId(productId, otherTenantId))
        .thenReturn(Optional.empty());

    assertThatThrownBy(() -> productService.getById(otherTenantId, productId))
        .isInstanceOf(CatalogException.class)
        .satisfies(
            ex -> {
              CatalogException ce = (CatalogException) ex;
              assertThat(ce.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
              assertThat(ce.getCode()).isEqualTo("PRODUCT_NOT_FOUND");
            });
  }
}
