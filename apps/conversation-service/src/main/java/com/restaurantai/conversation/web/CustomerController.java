package com.restaurantai.conversation.web;

import com.restaurantai.contracts.HttpHeadersConstants;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerDetailResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerSummaryResponse;
import com.restaurantai.conversation.security.AuthenticatedCaller;
import com.restaurantai.conversation.security.ConversationAccessGuard;
import com.restaurantai.conversation.service.CustomerService;
import java.util.List;
import java.util.UUID;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/customers")
public class CustomerController {

  private final CustomerService customerService;
  private final ConversationAccessGuard accessGuard;

  public CustomerController(
      CustomerService customerService, ConversationAccessGuard accessGuard) {
    this.customerService = customerService;
    this.accessGuard = accessGuard;
  }

  @GetMapping
  public List<CustomerSummaryResponse> list(
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = accessGuard.requireMember(tenantId, caller);
    return customerService.listCustomers(restaurantId);
  }

  @GetMapping("/{id}")
  public CustomerDetailResponse getById(
      @PathVariable UUID id,
      @RequestHeader(name = HttpHeadersConstants.TENANT_ID, required = false) String tenantId,
      @AuthenticationPrincipal AuthenticatedCaller caller) {
    UUID restaurantId = accessGuard.requireMember(tenantId, caller);
    return customerService.getCustomer(restaurantId, id);
  }
}
