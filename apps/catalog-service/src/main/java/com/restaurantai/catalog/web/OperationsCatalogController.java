package com.restaurantai.catalog.web;

import com.restaurantai.catalog.dto.CatalogDtos.CreateDeliveryZoneRequest;
import com.restaurantai.catalog.dto.CatalogDtos.DeliveryZoneResponse;
import com.restaurantai.catalog.dto.CatalogDtos.RestaurantHourResponse;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateDeliveryZoneRequest;
import com.restaurantai.catalog.dto.CatalogDtos.UpdateRestaurantHoursRequest;
import com.restaurantai.catalog.security.AuthenticatedCaller;
import com.restaurantai.catalog.security.CatalogTenantGuard;
import com.restaurantai.catalog.service.OperationsCatalogService;
import com.restaurantai.contracts.HttpHeadersConstants;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class OperationsCatalogController {

  private final OperationsCatalogService operationsCatalogService;
  private final CatalogTenantGuard tenantGuard;

  public OperationsCatalogController(
      OperationsCatalogService operationsCatalogService, CatalogTenantGuard tenantGuard) {
    this.operationsCatalogService = operationsCatalogService;
    this.tenantGuard = tenantGuard;
  }

  @GetMapping("/restaurant-hours")
  public List<RestaurantHourResponse> listHours(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return operationsCatalogService.listHours(restaurantId);
  }

  @PutMapping("/restaurant-hours")
  public List<RestaurantHourResponse> upsertHours(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody UpdateRestaurantHoursRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return operationsCatalogService.upsertHours(restaurantId, request);
  }

  @GetMapping("/delivery-zones")
  public List<DeliveryZoneResponse> listDeliveryZones(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return operationsCatalogService.listDeliveryZones(restaurantId);
  }

  @PostMapping("/delivery-zones")
  @ResponseStatus(HttpStatus.CREATED)
  public DeliveryZoneResponse createDeliveryZone(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody CreateDeliveryZoneRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return operationsCatalogService.createDeliveryZone(restaurantId, request);
  }

  @PatchMapping("/delivery-zones/{id}")
  public DeliveryZoneResponse updateDeliveryZone(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id,
      @Valid @RequestBody UpdateDeliveryZoneRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return operationsCatalogService.updateDeliveryZone(restaurantId, id, request);
  }
}
