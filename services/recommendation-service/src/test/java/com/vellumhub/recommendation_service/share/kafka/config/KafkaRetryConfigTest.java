package com.vellumhub.recommendation_service.share.kafka.config;

import com.vellumhub.recommendation_service.share.metrics.VellumHubMetrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;
import org.springframework.boot.kafka.autoconfigure.KafkaProperties;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class KafkaRetryConfigTest {

    @Test
    void dltLoggingDoesNotExposeRawPayload(CapturedOutput output) {
        KafkaRetryConfig config = new KafkaRetryConfig(new VellumHubMetrics(new SimpleMeterRegistry()));

        config.consumeDlt(
                "{\"password\":\"secret\",\"token\":\"full.jwt.value\"}".getBytes(StandardCharsets.UTF_8),
                "book-events.recommendation-service-dlt",
                "book-events",
                "boom"
        );

        assertThat(output)
                .contains("Kafka DLT message quarantined")
                .contains("originalTopic=book-events")
                .contains("dltTopic=book-events.recommendation-service-dlt")
                .contains("payloadBytes=");
        assertThat(output)
                .doesNotContain("secret")
                .doesNotContain("full.jwt.value")
                .doesNotContain("Message Payload");
    }

    @Test
    void dltConsumerCountsQuarantinedEvents() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        KafkaRetryConfig config = new KafkaRetryConfig(new VellumHubMetrics(meterRegistry));

        config.consumeDlt("{}".getBytes(StandardCharsets.UTF_8), "book-events.recommendation-service-dlt", "book-events", "boom");

        assertThat(meterRegistry.get("vellumhub.kafka.dlt.events")
                .tag("topic", "book-events")
                .tag("consumer_group", "recommendation-service-dlt-group")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void dltConsumerFallsBackToDltTopicWhenOriginalTopicHeaderIsMissing() {
        SimpleMeterRegistry meterRegistry = new SimpleMeterRegistry();
        KafkaRetryConfig config = new KafkaRetryConfig(new VellumHubMetrics(meterRegistry));

        config.consumeDlt("{}".getBytes(StandardCharsets.UTF_8), "engagement.ratings.v1.recommendation-service-dlt", null, null);

        assertThat(meterRegistry.get("vellumhub.kafka.dlt.events")
                .tag("topic", "engagement.ratings.v1")
                .tag("consumer_group", "recommendation-service-dlt-group")
                .counter()
                .count()).isEqualTo(1.0);
    }

    @Test
    void retryTopicDltHandlersAreNotAutoStarted() {
        KafkaRetryConfig config = new KafkaRetryConfig(new VellumHubMetrics(new SimpleMeterRegistry()));

        var retryConfig = config.defaultRetryConfig(new KafkaProperties(), 3000L);

        assertThat(retryConfig.getDestinationTopicProperties())
                .filteredOn(properties -> properties.isDltTopic())
                .isNotEmpty()
                .allSatisfy(properties -> assertThat(properties.autoStartDltHandler()).isFalse());
    }
}
