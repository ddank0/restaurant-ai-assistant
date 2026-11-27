package com.restaurantai.events;

import java.util.UUID;

public record MessageProcessedV1Data(
    UUID conversationId, String replyContent, UUID replyToMessageId) {}
