package com.restaurantai.catalog.web;

import com.restaurantai.catalog.dto.CatalogDtos.CreateProductOptionRequest;
import com.restaurantai.catalog.dto.CatalogDtos.CreateProductRequest;
import com.restaurantai.catalog.dto.CatalogDtos.ProductOptionResponse;
import com.restaurantai.catalog.dto.CatalogDtos.ProductResponse;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateAvailabilityRequest;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateProductRequest;
import com.restaurantai.catalog.security.AuthenticatedCaller;
import com.restaurantai.catalog.security.CatalogTenantGuard;
import com.restaurantai.catalog.service.ProductService;
import com.restaurantai.contracts.HttpHeadersConstants;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/products")
public class ProductController {

  private final ProductService productService;
  private final CatalogTenantGuard tenantGuard;

  public ProductController(ProductService productService, CatalogTenantGuard tenantGuard) {
    this.productService = productService;
    this.tenantGuard = tenantGuard;
  }

  @GetMapping
  public List<ProductResponse> list(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @RequestParam(required = false) UUID categoryId,
      @RequestParam(required = false) Boolean available) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return productService.list(restaurantId, categoryId, available);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public ProductResponse create(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody CreateProductRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return productService.create(restaurantId, request);
  }

  @GetMapping("/{id}")
  public ProductResponse getById(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return productService.getById(restaurantId, id);
  }

  @PatchMapping("/{id}")
  public ProductResponse update(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateProductRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return productService.update(restaurantId, id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    productService.delete(restaurantId, id);
  }

  @PatchMapping("/{id}/availability")
  public ProductResponse updateAvailability(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateAvailabilityRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return productService.updateAvailability(restaurantId, id, request);
  }

  @PostMapping("/{id}/options")
  @ResponseStatus(HttpStatus.CREATED)
  public ProductOptionResponse addOption(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @Valid @RequestBody CreateProductOptionRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return productService.addOption(restaurantId, id, request);
  }
}
