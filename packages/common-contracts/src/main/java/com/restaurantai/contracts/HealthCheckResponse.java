package com.restaurantai.contracts;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.Instant;
import java.util.Map;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record HealthCheckResponse(
    String status,
    String service,
    String version,
    Instant timestamp,
    long uptimeSeconds,
    Map<String, DependencyHealth> dependencies) {}
