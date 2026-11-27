package com.restaurantai.events;

import java.time.Instant;
import java.util.UUID;

public record DomainEvent<T>(
    UUID eventId,
    String eventType,
    Instant occurredAt,
    String producer,
    String correlationId,
    UUID tenantId,
    T data) {}
