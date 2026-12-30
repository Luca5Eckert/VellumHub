package com.vellumhub.recommendation_service.share.kafka;

import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.kafka.contracts.engagement.ReactionChangedEvent;
import org.apache.kafka.common.header.internals.RecordHeaders;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ReactionLifecycleSerializationTest {

    @Test
    void enrichedPayloadRoundTripsThroughTheKafkaTypeAlias() {
        var event = new ReactionChangedEvent(UUID.randomUUID(), Instant.parse("2026-09-19T12:00:00.123456Z"),
                42L, UUID.randomUUID(), UUID.randomUUID(), "POSITIVE", "VERY_POSITIVE", "VERY_POSITIVE", 1L);
        var headers = new RecordHeaders();
        String mapping = "reaction_changed_event:" + ReactionChangedEvent.class.getName();
        try (var serializer = new JsonSerializer<ReactionChangedEvent>();
             var deserializer = new JsonDeserializer<ReactionChangedEvent>()) {
            serializer.configure(Map.of(JsonSerializer.TYPE_MAPPINGS, mapping), false);
            deserializer.configure(Map.of(JsonDeserializer.TYPE_MAPPINGS, mapping,
                    JsonDeserializer.TRUSTED_PACKAGES, "com.vellumhub.kafka.contracts.engagement"), false);
            byte[] payload = serializer.serialize(KafkaTopics.ENGAGEMENT_REACTIONS, headers, event);
            assertThat(new String(headers.lastHeader("__TypeId__").value(), StandardCharsets.UTF_8))
                    .isEqualTo("reaction_changed_event");
            assertThat(deserializer.deserialize(KafkaTopics.ENGAGEMENT_REACTIONS, headers, payload))
                    .isEqualTo(event);
        }
    }
}
