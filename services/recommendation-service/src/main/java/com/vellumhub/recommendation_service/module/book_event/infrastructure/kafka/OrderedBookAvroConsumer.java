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
        this.decoder = decoder;
        this.projection = projection;
    }
    @KafkaListener(topics = KafkaTopics.BOOK_EVENTS,
            groupId = KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO,
            containerFactory = "orderedBookAvroContainerFactory")
    public void consume(ConsumerRecord<String, byte[]> record) {
        String group = KafkaConsumerGroups.RECOMMENDATION_BOOK_AVRO;
        String name = "BookChangedEvent";
        var sample = metrics.startKafkaProcessing();
        String result = "failure";
        try {
            var event = decoder.decode(record.topic(), record.key(), record.value());
            var outcome = projection.execute(event);
            if (outcome == EventProcessingOutcome.DUPLICATE) {
                metrics.recordKafkaDuplicate(record.topic(), name, group);
                result = "duplicate";
            } else {
                result = "success";
                log.debug("operation=book_projection_applied, bookId={}, eventId={}, kind={}, revision={}",
                        event.bookId(), event.eventId(), event.kind(), event.revision());
            }
            metrics.recordKafkaConsumed(record.topic(), name, group);
        } catch (RuntimeException failure) {
            metrics.recordKafkaConsumeFailed(record.topic(), name, group);
            log.error("operation=book_projection_failed, partition={}, offset={}",
                    record.partition(), record.offset(), failure);
            throw failure;
        } finally {
            metrics.recordKafkaProcessingDuration(sample, record.topic(), name, group, result);
        }
    }
}
