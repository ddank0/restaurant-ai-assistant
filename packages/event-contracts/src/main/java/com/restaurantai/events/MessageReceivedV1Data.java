package com.restaurantai.events;

import java.util.UUID;

public record MessageReceivedV1Data(
    UUID messageId, UUID conversationId, UUID customerId, String channel, String content) {}
