package com.vellumhub.recommendation_service.module.book_event.infrastructure.kafka;

import com.vellumhub.kafka.avro.BookAvroDecoder;
import com.vellumhub.kafka.contracts.KafkaConsumerGroups;
import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.recommendation_service.module.book_event.application.use_case.ApplyBookEventUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

import com.vellumhub.recommendation_service.share.metrics.VellumHubMetrics;
import com.vellumhub.recommendation_service.share.application.EventProcessingOutcome;
import io.micrometer.core.instrument.Timer;
import lombok.extern.slf4j.Slf4j;

/** Raw Kafka wire is preserved for OrderedKafkaRecovery/DLT and original-offset replay. */
@Slf4j
@Component
public class OrderedBookAvroConsumer {
    private final BookAvroDecoder decoder;
    private final ApplyBookEventUseCase projection;
    private final VellumHubMetrics metrics;

    public OrderedBookAvroConsumer(BookAvroDecoder decoder, ApplyBookEventUseCase projection, VellumHubMetrics metrics) {
        this.metrics = metrics;
        this.decoder = decoder; this.projection = projection;
    }
    @KafkaListener(topics = KafkaTopics.BOOK_EVENTS,
            groupId = KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO,
            containerFactory = "orderedBookAvroContainerFactory")
    public void consume(ConsumerRecord<String, byte[]> record) {
        var event = decoder.decode(record.topic(), record.key(), record.value());
        Timer.Sample sample=metrics.startKafkaProcessing();
        try {
            EventProcessingOutcome outcome = projection.execute(event);
            if (outcome == EventProcessingOutcome.DUPLICATE) {
                metrics.recordKafkaDuplicate(KafkaTopics.BOOK_EVENTS,"BookChangedEvent",KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO);
                log.debug("operation=book_event_duplicate, bookId={}, eventId={}, revision={}",
                        event.bookId(),event.eventId(),event.revision());
            }
            metrics.recordKafkaConsumed(KafkaTopics.BOOK_EVENTS,"BookChangedEvent",KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO);
            metrics.recordKafkaProcessingDuration(sample,KafkaTopics.BOOK_EVENTS,"BookChangedEvent",
                    KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO,
                    outcome == EventProcessingOutcome.DUPLICATE ? "duplicate" : "success");
            if (outcome == EventProcessingOutcome.APPLIED)
                log.debug("operation=book_projection_applied, bookId={}, eventId={}, kind={}, revision={}",
                    event.bookId(),event.eventId(),event.kind(),event.revision());
        } catch(RuntimeException ex) {
            metrics.recordKafkaConsumeFailed(KafkaTopics.BOOK_EVENTS,"BookChangedEvent",
                    KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO);
            metrics.recordKafkaProcessingDuration(sample,KafkaTopics.BOOK_EVENTS,"BookChangedEvent",
                    KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO,"failure");
            log.error("operation=book_projection_failed, bookId={}, eventId={}, kind={}, revision={}",
                    event.bookId(),event.eventId(),event.kind(),event.revision(),ex);
            throw ex;
        }
    }
}
