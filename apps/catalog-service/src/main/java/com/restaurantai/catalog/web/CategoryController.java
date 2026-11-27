package com.restaurantai.catalog.web;

import com.restaurantai.catalog.dto.CatalogDtos.CategoryResponse;
import com.restaurantai.catalog.dto.CatalogDtos.CreateCategoryRequest;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateCategoryRequest;
import com.restaurantai.catalog.security.AuthenticatedCaller;
import com.restaurantai.catalog.security.CatalogTenantGuard;
import com.restaurantai.catalog.service.CategoryService;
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
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/categories")
public class CategoryController {

  private final CategoryService categoryService;
  private final CatalogTenantGuard tenantGuard;

  public CategoryController(CategoryService categoryService, CatalogTenantGuard tenantGuard) {
    this.categoryService = categoryService;
    this.tenantGuard = tenantGuard;
  }

  @GetMapping
  public List<CategoryResponse> list(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return categoryService.list(restaurantId);
  }

  @PostMapping
  @ResponseStatus(HttpStatus.CREATED)
  public CategoryResponse create(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody CreateCategoryRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return categoryService.create(restaurantId, request);
  }

  @PatchMapping("/{id}")
  public CategoryResponse update(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateCategoryRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return categoryService.update(restaurantId, id, request);
  }

  @DeleteMapping("/{id}")
  @ResponseStatus(HttpStatus.NO_CONTENT)
  public void delete(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    categoryService.delete(restaurantId, id);
  }
}
