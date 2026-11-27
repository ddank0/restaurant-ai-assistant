package com.restaurantai.contracts;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record DependencyHealth(String status, Long latencyMs, String message) {

  public static DependencyHealth up(long latencyMs) {
    return new DependencyHealth("up", latencyMs, null);
  }

  public static DependencyHealth down(long latencyMs, String message) {
    return new DependencyHealth("down", latencyMs, message);
  }
}
