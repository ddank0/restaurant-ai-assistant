package com.restaurantai.conversation.service;

import com.restaurantai.conversation.domain.CustomerEntity;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerAddressResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerDetailResponse;
import com.restaurantai.conversation.dto.ConversationDtos.CustomerSummaryResponse;
import com.restaurantai.conversation.exception.ConversationException;
import com.restaurantai.conversation.repository.CustomerAddressRepository;
import com.restaurantai.conversation.repository.CustomerRepository;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CustomerService {

  private final CustomerRepository customerRepository;
  private final CustomerAddressRepository customerAddressRepository;

  public CustomerService(
      CustomerRepository customerRepository,
      CustomerAddressRepository customerAddressRepository) {
    this.customerRepository = customerRepository;
    this.customerAddressRepository = customerAddressRepository;
  }

  @Transactional(readOnly = true)
  public List<CustomerSummaryResponse> listCustomers(UUID restaurantId) {
    return customerRepository.findByRestaurantIdOrderByCreatedAtDesc(restaurantId).stream()
        .map(ConversationService::toCustomerSummary)
        .toList();
  }

  @Transactional(readOnly = true)
  public CustomerDetailResponse getCustomer(UUID restaurantId, UUID customerId) {
    CustomerEntity customer =
        customerRepository
            .findByIdAndRestaurantId(customerId, restaurantId)
            .orElseThrow(
                () ->
                    new ConversationException(
                        HttpStatus.NOT_FOUND,
                        "CUSTOMER_NOT_FOUND",
                        "Customer not found for this restaurant"));

    List<CustomerAddressResponse> addresses =
        customerAddressRepository.findByCustomerId(customerId).stream()
            .map(ConversationService::toCustomerAddressResponse)
            .toList();

    return new CustomerDetailResponse(
        customer.getId(),
        customer.getRestaurantId(),
        customer.getName(),
        customer.getPhone(),
        customer.getEmail(),
        addresses,
        customer.getCreatedAt(),
        customer.getUpdatedAt());
  }
}
