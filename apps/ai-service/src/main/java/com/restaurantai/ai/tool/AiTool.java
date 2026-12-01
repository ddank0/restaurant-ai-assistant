package com.restaurantai.ai.tool;

import java.util.Map;

public interface AiTool {

  String name();

  String description();

  int sortOrder();

  Map<String, Object> parametersSchema();

  ToolExecutionOutcome execute(Map<String, Object> arguments, ToolExecutionContext context);
}
