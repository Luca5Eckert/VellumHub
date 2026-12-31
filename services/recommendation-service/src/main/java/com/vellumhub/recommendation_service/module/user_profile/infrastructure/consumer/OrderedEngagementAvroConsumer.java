package com.vellumhub.recommendation_service.module.user_profile.infrastructure.consumer;

import com.vellumhub.recommendation_service.share.metrics.VellumHubMetrics;
import com.vellumhub.recommendation_service.share.application.EventProcessingOutcome;
import com.vellumhub.kafka.avro.EngagementAvroDecoder;
import com.vellumhub.kafka.contracts.KafkaConsumerGroups;
import com.vellumhub.kafka.contracts.KafkaTopics;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

/** One application pipeline, distinct wire listeners: no duplicate UserProfile projection. */
@Component
public class OrderedEngagementAvroConsumer {
    private final VellumHubMetrics metrics;
    private final EngagementAvroDecoder decoder;
    private final EngagementEventProcessor processor;

    public OrderedEngagementAvroConsumer(EngagementAvroDecoder decoder,
            EngagementEventProcessor processor, VellumHubMetrics metrics) {
        this.metrics = metrics;
        this.decoder=decoder; this.processor=processor;
    }

    @KafkaListener(topics=KafkaTopics.ENGAGEMENT_RATINGS,
            groupId=KafkaConsumerGroups.RECOMMENDATION_RATINGS_AVRO,
            containerFactory="orderedRatingAvroContainerFactory")
    public void ratings(ConsumerRecord<String,byte[]> record) {
        consume(record, KafkaConsumerGroups.RECOMMENDATION_RATINGS_AVRO);
    }

    @KafkaListener(topics=KafkaTopics.ENGAGEMENT_REACTIONS,
            groupId=KafkaConsumerGroups.RECOMMENDATION_REACTIONS_AVRO,
            containerFactory="orderedReactionAvroContainerFactory")
    public void reactions(ConsumerRecord<String,byte[]> record) {
        consume(record, KafkaConsumerGroups.RECOMMENDATION_REACTIONS_AVRO);
    }

    private void consume(ConsumerRecord<String, byte[]> record, String group) {
        String name = "UndecodableEvent";
        var sample = metrics.startKafkaProcessing();
        String result = "failure";
        try {
            var event = decoder.decode(record.topic(), record.key(), record.value());
            name = event.getClass().getSimpleName();
            var outcome = processor.apply(event);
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
