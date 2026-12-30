package com.vellumhub.engagement_service.share.config;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import com.vellumhub.engagement_service.share.metrics.VellumHubMetrics;
import com.vellumhub.kafka.contracts.KafkaConsumerGroups;
import com.vellumhub.kafka.contracts.KafkaTopics;
import org.springframework.messaging.handler.annotation.Header;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.KafkaHeaders;


@ConditionalOnProperty(name = "app.kafka.json-listeners.enabled", havingValue = "true", matchIfMissing = true)
@Configuration
@Slf4j
public class KafkaRetryConfig {

    private static final String DLT_CONSUMER_GROUP = KafkaConsumerGroups.ENGAGEMENT_SERVICE_DLT;

    private final VellumHubMetrics metrics;

    public KafkaRetryConfig(VellumHubMetrics metrics) {
        this.metrics = metrics;
    }

    @KafkaListener(
            topicPattern = KafkaTopics.DLT_PATTERN,
            groupId = KafkaConsumerGroups.ENGAGEMENT_SERVICE_DLT,
            containerFactory = "dltKafkaListenerContainerFactory"
    )
    public void consumeDlt(
            byte[] payload,
            @Header(KafkaHeaders.RECEIVED_TOPIC) String topic,
            @Header(name = KafkaHeaders.ORIGINAL_TOPIC, required = false) String originalTopic,
            @Header(name = KafkaHeaders.EXCEPTION_MESSAGE, required = false) String errorMessage
    ) {

        String quarantinedTopic = originalTopic(topic, originalTopic);
        metrics.recordKafkaDlt(quarantinedTopic, DLT_CONSUMER_GROUP);
        log.error(
                "Kafka DLT message quarantined. operation=kafka_dlt_quarantine, event_type=kafka_dlt, originalTopic={}, dltTopic={}, error={}, payloadBytes={}",
                quarantinedTopic,
                topic,
                errorMessage == null ? "unknown" : "redacted",
                payloadByteLength(payload)
        );

    }

    private String originalTopic(String dltTopic, String originalTopic) {
        if (originalTopic != null && !originalTopic.isBlank()) {
            return originalTopic;
        }
        if (dltTopic != null && dltTopic.endsWith("." + "engagement-service" + KafkaTopics.DLT_SUFFIX)) {
            return dltTopic.substring(0, dltTopic.length() - ("." + "engagement-service" + KafkaTopics.DLT_SUFFIX).length());
        }
        if (dltTopic != null && dltTopic.endsWith(KafkaTopics.DLT_SUFFIX)) {
            return dltTopic.substring(0, dltTopic.length() - KafkaTopics.DLT_SUFFIX.length());
        }
        return "unknown";
    }

    private int payloadByteLength(byte[] payload) {
        return payload == null ? 0 : payload.length;
    }
}
