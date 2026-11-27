package com.restaurantai.contracts;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ApiErrorResponse(
    int statusCode, String code, String message, List<Object> details, String correlationId) {}
