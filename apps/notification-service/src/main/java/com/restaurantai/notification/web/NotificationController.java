package com.restaurantai.notification.web;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.notification.domain.NotificationStatus;
import com.restaurantai.notification.dto.NotificationDtos.NotificationResponse;
import com.restaurantai.notification.dto.NotificationDtos.NotificationTemplateResponse;
import com.restaurantai.notification.security.AuthenticatedCaller;
import com.restaurantai.notification.security.NotificationTenantGuard;
import com.restaurantai.notification.service.NotificationService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
public class NotificationController {

  private final NotificationService notificationService;
  private final NotificationTenantGuard tenantGuard;

  public NotificationController(
      NotificationService notificationService, NotificationTenantGuard tenantGuard) {
    this.notificationService = notificationService;
    this.tenantGuard = tenantGuard;
  }

  @GetMapping("/notifications")
  public List<NotificationResponse> listNotifications(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @RequestParam(required = false) NotificationStatus status) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return notificationService.listNotifications(restaurantId, status);
  }

  @GetMapping("/notifications/{id}")
  public NotificationResponse getNotification(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return notificationService.getById(restaurantId, id);
  }

  @PatchMapping("/notifications/{id}/read")
  public NotificationResponse markAsRead(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @PathVariable UUID id) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return notificationService.markAsRead(restaurantId, id);
  }

  @GetMapping("/notification-templates")
  public List<NotificationTemplateResponse> listTemplates(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    tenantGuard.requireMember(tenantId, caller);
    return notificationService.listTemplates();
  }
}
