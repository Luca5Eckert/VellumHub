package com.vellumhub.kafka.contracts.engagement;

import java.time.Instant;
import java.util.UUID;

public record ReactionChangedEvent(
        UUID eventId,
        Instant occurredAt,
        Long reactionId,
        UUID userId,
        UUID bookId,
        String oldTypeReaction,
        String newTypeReaction,
        Long revision
) {}
