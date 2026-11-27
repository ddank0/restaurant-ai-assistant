package com.restaurantai.conversation.web;

import com.restaurantai.contracts.ApiErrorResponse;
import com.restaurantai.conversation.exception.ConversationException;
import com.restaurantai.observability.CorrelationIdFilter;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ConversationExceptionHandler {

  private static final Logger log = LoggerFactory.getLogger(ConversationExceptionHandler.class);

  @ExceptionHandler(ConversationException.class)
  public ResponseEntity<ApiErrorResponse> handleConversationException(ConversationException ex) {
    return ResponseEntity.status(ex.getStatus())
        .body(
            new ApiErrorResponse(
                ex.getStatus().value(), ex.getCode(), ex.getMessage(), List.of(), correlationId()));
  }

  @ExceptionHandler(MethodArgumentNotValidException.class)
  public ResponseEntity<ApiErrorResponse> handleValidationException(
      MethodArgumentNotValidException ex) {
    List<Object> details =
        ex.getBindingResult().getFieldErrors().stream()
            .map(
                err ->
                    (Object)
                        Map.of(
                            "field",
                            err.getField(),
                            "message",
                            err.getDefaultMessage() != null ? err.getDefaultMessage() : "Invalid"))
            .toList();

    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(
            new ApiErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                "VALIDATION_ERROR",
                "Request validation failed",
                details,
                correlationId()));
  }

  @ExceptionHandler({
    HttpMessageNotReadableException.class,
    MethodArgumentTypeMismatchException.class
  })
  public ResponseEntity<ApiErrorResponse> handleBadRequest(Exception ex) {
    return ResponseEntity.status(HttpStatus.BAD_REQUEST)
        .body(
            new ApiErrorResponse(
                HttpStatus.BAD_REQUEST.value(),
                "BAD_REQUEST",
                "Invalid request payload or parameter",
                List.of(),
                correlationId()));
  }

  @ExceptionHandler(Exception.class)
  public ResponseEntity<ApiErrorResponse> handleGeneric(Exception ex) {
    log.error("Unhandled exception in conversation-service", ex);
    return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
        .body(
            new ApiErrorResponse(
                HttpStatus.INTERNAL_SERVER_ERROR.value(),
                "INTERNAL_SERVER_ERROR",
                "Unexpected internal error",
                List.of(),
                correlationId()));
  }

  private String correlationId() {
    String id = MDC.get(CorrelationIdFilter.MDC_KEY);
    return id != null ? id : "";
  }
}
