package com.restaurantai.ai.tool;

import java.util.Map;

public record ToolExecutionOutcome(String status, Map<String, Object> result) {

  public static final String STATUS_SUCCESS = "SUCCESS";
  public static final String STATUS_REJECTED = "REJECTED";
  public static final String STATUS_ERROR = "ERROR";

  public static ToolExecutionOutcome success(Map<String, Object> result) {
    return new ToolExecutionOutcome(STATUS_SUCCESS, result);
  }

  public static ToolExecutionOutcome rejected(Map<String, Object> result) {
    return new ToolExecutionOutcome(STATUS_REJECTED, result);
  }

  public static ToolExecutionOutcome error(Map<String, Object> result) {
    return new ToolExecutionOutcome(STATUS_ERROR, result);
  }
}
