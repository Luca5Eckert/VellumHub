package com.vellumhub.kafka.contracts;

import com.vellumhub.kafka.contracts.engagement.RatingCreatedEvent;
import com.vellumhub.kafka.contracts.engagement.ReactionChangedEvent;
import com.vellumhub.kafka.contracts.engagement.RatingUpdatedEvent;
import com.vellumhub.kafka.contracts.user.CreateUserPreferenceEvent;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;

class KafkaContractsTest {

    @Test
    void shouldExposeCanonicalTopicNames() {
        assertEquals("reading-progress-events", KafkaTopics.READING_PROGRESS);
        assertEquals("engagement.ratings.v1", KafkaTopics.ENGAGEMENT_RATINGS);
        assertEquals("engagement.reactions.v1", KafkaTopics.ENGAGEMENT_REACTIONS);
        assertEquals("book-events", KafkaTopics.BOOK_EVENTS);
        assertEquals("created-user-preference", KafkaTopics.CREATED_USER_PREFERENCE);
        assertEquals(".*-dlt", KafkaTopics.DLT_PATTERN);
        assertEquals("-dlt", KafkaTopics.DLT_SUFFIX);
    }

    @Test
    void shouldExposeCanonicalTypeAliases() {
        assertEquals("reaction_changed_event", KafkaTypeAliases.REACTION_CHANGED_EVENT);
        assertEquals("created_user_preference", KafkaTypeAliases.CREATED_USER_PREFERENCE);
    }

    @Test
    void shouldExposeCanonicalConsumerGroups() {
        assertEquals("engagement-service", KafkaConsumerGroups.ENGAGEMENT_SERVICE);
        assertEquals("engagement-service-dlt-group", KafkaConsumerGroups.ENGAGEMENT_SERVICE_DLT);
        assertEquals("recommendation-service", KafkaConsumerGroups.RECOMMENDATION_SERVICE);
        assertEquals("recommendation-service-dlt-group", KafkaConsumerGroups.RECOMMENDATION_SERVICE_DLT);
        assertEquals("recommendation_service_group", KafkaConsumerGroups.RECOMMENDATION_USER_PROFILE);
        assertEquals("recommendation-group", KafkaConsumerGroups.RECOMMENDATION_GROUP);
        assertEquals("recommendation-group-test", KafkaConsumerGroups.RECOMMENDATION_GROUP_TEST);
    }

    @Test
    void shouldInstantiateAllSharedEventPayloads() {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-09-14T12:00:00Z");
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();
        UUID progressId = UUID.randomUUID();
        List<String> genres = List.of("Fantasy");

        assertNotNull(new RatingCreatedEvent(eventId, occurredAt, 10L, userId, bookId, 5, 0L));
        assertNotNull(new RatingUpdatedEvent(eventId, occurredAt, 10L, userId, bookId, 3, 5, true, 1L));
        assertNotNull(new ReactionChangedEvent(eventId, occurredAt, 20L, userId, bookId, "POSITIVE", "VERY_POSITIVE"));
        assertNotNull(new CreateUserPreferenceEvent(userId, genres, "About"));
    }

    @Test
    void shouldRepresentCreationWithoutSyntheticPreviousStars() {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-09-14T12:00:00Z");
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();

        RatingCreatedEvent event = new RatingCreatedEvent(
                eventId,
                occurredAt,
                42L,
                userId,
                bookId,
                4, 0L
        );

        assertEquals(eventId, event.eventId());
        assertEquals(occurredAt, event.occurredAt());
        assertEquals(42L, event.ratingId());
        assertEquals(userId, event.userId());
        assertEquals(bookId, event.bookId());
        assertEquals(0L, event.revision());
        assertEquals(4, event.stars());
    }

    @Test
    void shouldRepresentReactionLifecycleTransition() {
        UUID eventId = UUID.randomUUID();
        Instant occurredAt = Instant.parse("2026-09-19T12:00:00Z");
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();

        ReactionChangedEvent event = new ReactionChangedEvent(
                eventId,
                occurredAt,
                24L,
                userId,
                bookId,
                "POSITIVE",
                "VERY_POSITIVE"
        );

        assertEquals(eventId, event.eventId());
        assertEquals(occurredAt, event.occurredAt());
        assertEquals(24L, event.reactionId());
        assertEquals(userId, event.userId());
        assertEquals(bookId, event.bookId());
        assertEquals("POSITIVE", event.oldTypeReaction());
        assertEquals("VERY_POSITIVE", event.newTypeReaction());
        assertEquals("VERY_POSITIVE", event.typeReaction());
        assertEquals("VERY_POSITIVE", event.resultingTypeReaction());
    }

    @Test
    @SuppressWarnings("removal")
    void shouldKeepLegacyReactionPayloadReadableDuringMigration() {
        UUID userId = UUID.randomUUID();
        UUID bookId = UUID.randomUUID();

        ReactionChangedEvent event = new ReactionChangedEvent(userId, bookId, "POSITIVE");

        assertNull(event.eventId());
        assertNull(event.occurredAt());
        assertNull(event.reactionId());
        assertNull(event.oldTypeReaction());
        assertEquals("POSITIVE", event.resultingTypeReaction());
    }
}
