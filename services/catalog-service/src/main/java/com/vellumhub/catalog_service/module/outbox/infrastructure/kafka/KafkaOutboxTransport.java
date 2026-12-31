package com.vellumhub.catalog_service.module.outbox.infrastructure.kafka;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.vellumhub.catalog_service.module.outbox.application.model.OutboxRecord;
import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.kafka.contracts.book.BookChangedEvent;
import com.vellumhub.kafka.contracts.readingprogress.ReadingProgressChangedEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.support.SendResult;
import org.springframework.stereotype.Component;
import java.util.concurrent.CompletableFuture;

/**
 * Single transport shared by Book and Reading Progress.
 * The allowlist prevents persisting arbitrary class names as deserialization instructions.
 */
@Component
@ConditionalOnProperty(name="app.outbox.enabled", havingValue="true")
public class KafkaOutboxTransport {
    private final BookAvroPublisher avro;
    private final ReadingProgressAvroPublisher readingAvro;
    private final JsonMapper mapper = JsonMapper.builder().findAndAddModules().build();

    public KafkaOutboxTransport(BookAvroPublisher avro, ReadingProgressAvroPublisher readingAvro) {
        this.avro = java.util.Objects.requireNonNull(avro);
        this.readingAvro = java.util.Objects.requireNonNull(readingAvro);
    }

    public CompletableFuture<SendResult<String, Object>> send(OutboxRecord record) {
        if ("ReadingProgressChangedEvent".equals(record.eventType())) {
            if (!KafkaTopics.READING_PROGRESS.equals(record.topic()) ||
                    record.payloadSchemaVersion() != 1)
                throw new IllegalArgumentException("Unsupported Reading Progress Avro route");
            try {
                ReadingProgressChangedEvent event =
                        mapper.readValue(record.payload(), ReadingProgressChangedEvent.class);
                if (!record.eventId().equals(event.eventId()) ||
                        !record.messageKey().equals(event.bookProgressId().toString()))
                    throw new IllegalArgumentException("Reading Progress Outbox identity mismatch");
                return readingAvro.send(record.topic(), record.messageKey(), event);
            } catch (JsonProcessingException ex) {
                throw new IllegalArgumentException("Invalid Reading Progress Outbox JSONB", ex);
            }
        }
        if (!"BookChangedEvent".equals(record.eventType()) ||
                !KafkaTopics.BOOK_EVENTS.equals(record.topic()) ||
                record.payloadSchemaVersion() != 1)
            throw new IllegalArgumentException("Unsupported Book Avro outbox routing");
        try {
            BookChangedEvent event = mapper.readValue(record.payload(), BookChangedEvent.class);
            if (!record.eventId().equals(event.eventId()) ||
                    !record.messageKey().equals(event.bookId().toString()))
                throw new IllegalArgumentException("Outbox Book identity differs from JSON payload");
            return avro.send(record.topic(), record.messageKey(), event);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid Book JSONB, eventId=" + record.eventId(), ex);
        }
    }
}
