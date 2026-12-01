package com.restaurantai.contracts;

public final class HttpHeadersConstants {

  public static final String CORRELATION_ID = "X-Correlation-Id";
  public static final String TENANT_ID = "X-Tenant-Id";
  public static final String IDEMPOTENCY_KEY = "Idempotency-Key";
  public static final String CONVERSATION_TOKEN = "X-Conversation-Token";
  public static final String INTERNAL_SERVICE_KEY = "X-Internal-Service-Key";

  private HttpHeadersConstants() {}
}
