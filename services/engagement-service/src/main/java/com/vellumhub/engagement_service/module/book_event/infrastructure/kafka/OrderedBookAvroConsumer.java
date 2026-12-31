package com.vellumhub.engagement_service.module.book_event.infrastructure.kafka;

import com.vellumhub.engagement_service.share.metrics.VellumHubMetrics;
import com.vellumhub.kafka.avro.BookAvroDecoder;
import com.vellumhub.kafka.contracts.KafkaConsumerGroups;
import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.engagement_service.module.book_event.application.use_case.ApplyBookEventUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Raw Kafka wire is preserved for OrderedKafkaRecovery/DLT and original-offset replay. */
@Component
public class OrderedBookAvroConsumer {
    private final VellumHubMetrics metrics;
    private final BookAvroDecoder decoder;
    private final ApplyBookEventUseCase projection;
    public OrderedBookAvroConsumer(BookAvroDecoder decoder, ApplyBookEventUseCase projection, VellumHubMetrics metrics) {
        this.metrics = metrics;
        this.decoder = decoder; this.projection = projection;
    }
    @KafkaListener(topics = KafkaTopics.BOOK_EVENTS,
            groupId = KafkaConsumerGroups.ENGAGEMENT_BOOK_AVRO,
            containerFactory = "orderedBookAvroContainerFactory")
    public void consume(ConsumerRecord<String, byte[]> record) {
        String group = KafkaConsumerGroups.ENGAGEMENT_BOOK_AVRO;
        String name = "BookChangedEvent";
        var sample = metrics.startKafkaProcessing();
        String result = "failure";
        try {
            var event = decoder.decode(record.topic(), record.key(), record.value());
            projection.execute(event);
            result = "success";
            metrics.recordKafkaConsumed(record.topic(), name, group);
        } catch (RuntimeException failure) {
            metrics.recordKafkaConsumeFailed(record.topic(), name, group);
            throw failure;
        } finally {
            metrics.recordKafkaProcessingDuration(sample, record.topic(), name, group, result);
        }
    }
}
