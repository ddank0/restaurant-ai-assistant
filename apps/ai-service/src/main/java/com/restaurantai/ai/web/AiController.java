package com.restaurantai.ai.web;

import com.restaurantai.ai.dto.AiDtos.AiConfigurationResponse;
import com.restaurantai.ai.dto.AiDtos.AiRespondRequest;
import com.restaurantai.ai.dto.AiDtos.AiRespondResponse;
import com.restaurantai.ai.dto.AiDtos.AiToolMetadataResponse;
import com.restaurantai.ai.dto.AiDtos.AiUsageSummaryResponse;
import com.restaurantai.ai.dto.AiDtos.UpdateAiConfigurationRequest;
import com.restaurantai.ai.security.AiTenantGuard;
import com.restaurantai.ai.security.AuthenticatedCaller;
import com.restaurantai.ai.service.AiConfigurationService;
import com.restaurantai.ai.service.AiOrchestrationService;
import com.restaurantai.ai.service.AiUsageService;
import com.restaurantai.ai.tool.AiToolRegistry;
import com.restaurantai.contracts.HttpHeadersConstants;
import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
public class AiController {

  private final AiTenantGuard tenantGuard;
  private final AiOrchestrationService orchestrationService;
  private final AiConfigurationService configurationService;
  private final AiUsageService usageService;
  private final AiToolRegistry toolRegistry;

  public AiController(
      AiTenantGuard tenantGuard,
      AiOrchestrationService orchestrationService,
      AiConfigurationService configurationService,
      AiUsageService usageService,
      AiToolRegistry toolRegistry) {
    this.tenantGuard = tenantGuard;
    this.orchestrationService = orchestrationService;
    this.configurationService = configurationService;
    this.usageService = usageService;
    this.toolRegistry = toolRegistry;
  }

  @PostMapping("/respond")
  public AiRespondResponse respond(
      @RequestHeader(value = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody AiRespondRequest request) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return orchestrationService.respondForOperator(
        restaurantId, request.conversationId(), request.message());
  }

  @GetMapping("/configuration")
  public AiConfigurationResponse getConfiguration(
      @RequestHeader(value = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return configurationService.getConfigurationResponse(restaurantId);
  }

  @PatchMapping("/configuration")
  public AiConfigurationResponse updateConfiguration(
      @RequestHeader(value = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller,
      @Valid @RequestBody UpdateAiConfigurationRequest request) {
    UUID restaurantId = tenantGuard.requireAdmin(tenantId, caller);
    return configurationService.updateConfiguration(restaurantId, request);
  }

  @GetMapping("/usage")
  public AiUsageSummaryResponse getUsage(
      @RequestHeader(value = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = tenantGuard.requireMember(tenantId, caller);
    return usageService.getUsageSummary(restaurantId);
  }

  @GetMapping("/tools")
  public List<AiToolMetadataResponse> listTools(
      @RequestHeader(value = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    tenantGuard.requireMember(tenantId, caller);
    return toolRegistry.listDefinitions().stream()
        .map(d -> new AiToolMetadataResponse(d.name(), d.description(), d.parametersSchema()))
        .toList();
  }
}
