package com.vellumhub.recommendation_service.module.reading_progress.infrastructure.kafka;

import com.vellumhub.recommendation_service.share.metrics.VellumHubMetrics;
import com.vellumhub.recommendation_service.share.application.EventProcessingOutcome;
import com.vellumhub.kafka.avro.ReadingProgressAvroDecoder;
import com.vellumhub.kafka.contracts.KafkaConsumerGroups;
import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.recommendation_service.module.reading_progress.application.use_case.ProcessOrderedReadingProgressUseCase;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** Apply each revision through the transactional checkpoint. */
@Component
public class OrderedReadingProgressAvroConsumer {
    private final VellumHubMetrics metrics;
    private final ReadingProgressAvroDecoder decoder;
    private final ProcessOrderedReadingProgressUseCase projection;

    public OrderedReadingProgressAvroConsumer(ReadingProgressAvroDecoder decoder,
            ProcessOrderedReadingProgressUseCase projection, VellumHubMetrics metrics) {
        this.metrics = metrics;
        this.decoder = decoder;
        this.projection = projection;
    }

    @KafkaListener(topics=KafkaTopics.READING_PROGRESS,
            groupId=KafkaConsumerGroups.RECOMMENDATION_READING_PROGRESS_AVRO,
            containerFactory="orderedReadingProgressAvroContainerFactory")
    public void consume(ConsumerRecord<String,byte[]> record) {
        String group = KafkaConsumerGroups.RECOMMENDATION_READING_PROGRESS_AVRO;
        String name = "ReadingProgressChangedEvent";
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
            }
            metrics.recordKafkaConsumed(record.topic(), name, group);
        } catch (RuntimeException failure) {
            metrics.recordKafkaConsumeFailed(record.topic(), name, group);
            throw failure;
        } finally {
            metrics.recordKafkaProcessingDuration(sample, record.topic(), name, group, result);
        }
    }
}
