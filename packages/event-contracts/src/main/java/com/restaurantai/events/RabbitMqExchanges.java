package com.restaurantai.events;

public final class RabbitMqExchanges {

  public static final String DOMAIN_EVENTS = "restaurant.events";
  public static final String DEAD_LETTER = "restaurant.events.dlx";

  private RabbitMqExchanges() {}
}
