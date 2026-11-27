package com.restaurantai.events;

public final class EventTypes {

  public static final String RESTAURANT_CREATED_V1 = "restaurant.created.v1";
  public static final String MESSAGE_RECEIVED_V1 = "message.received.v1";
  public static final String MESSAGE_PROCESSED_V1 = "message.processed.v1";
  public static final String ORDER_CREATED_V1 = "order.created.v1";
  public static final String ORDER_STATUS_CHANGED_V1 = "order.status_changed.v1";
  public static final String PRODUCT_AVAILABILITY_CHANGED_V1 = "product.availability_changed.v1";

  private EventTypes() {}
}
