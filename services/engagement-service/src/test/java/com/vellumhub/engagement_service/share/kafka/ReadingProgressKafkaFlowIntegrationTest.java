package com.vellumhub.engagement_service.share.kafka;

import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.kafka.contracts.readingprogress.ReadingProgressChangedEvent;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.test.context.EmbeddedKafka;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.annotation.DirtiesContext;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

@Testcontainers
@DirtiesContext
@EmbeddedKafka(partitions = 1, bootstrapServersProperty = "spring.kafka.bootstrap-servers",
        topics = {KafkaTopics.READING_PROGRESS})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.MOCK, properties = {
        "spring.jpa.hibernate.ddl-auto=validate", "spring.flyway.enabled=true",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect",
        "spring.kafka.consumer.key-deserializer=org.apache.kafka.common.serialization.StringDeserializer",
        "spring.kafka.consumer.value-deserializer=org.springframework.kafka.support.serializer.ErrorHandlingDeserializer",
        "spring.kafka.consumer.properties.spring.deserializer.value.delegate.class=org.springframework.kafka.support.serializer.JsonDeserializer",
        "spring.kafka.consumer.properties.spring.json.trusted.packages=com.vellumhub.kafka.contracts.readingprogress",
        "spring.kafka.consumer.properties.spring.json.type.mapping=reading_progress_changed_event:com.vellumhub.kafka.contracts.readingprogress.ReadingProgressChangedEvent",
        "spring.kafka.consumer.auto-offset-reset=earliest",
        "spring.kafka.producer.key-serializer=org.apache.kafka.common.serialization.StringSerializer",
        "spring.kafka.producer.value-serializer=org.springframework.kafka.support.serializer.JsonSerializer",
        "spring.kafka.producer.properties.spring.json.type.mapping=reading_progress_changed_event:com.vellumhub.kafka.contracts.readingprogress.ReadingProgressChangedEvent",
        "management.health.kafka.enabled=false",
        "jwt.public-key-location=classpath:security/test-public.pem"
})
class ReadingProgressKafkaFlowIntegrationTest {
    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:15-alpine");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
    }

    @Autowired KafkaTemplate<String, Object> kafka;
    @Autowired JdbcTemplate jdbc;


    @Test
    void orderedReadingProgressConsumesOncePerRevision() throws Exception {
        UUID book = UUID.randomUUID();
        UUID user = UUID.randomUUID();
        UUID progress = UUID.randomUUID();
        jdbc.update("INSERT INTO book_snapshot(book_id) VALUES (?)", book);
        var created = new ReadingProgressChangedEvent(
                UUID.randomUUID(), Instant.now(), progress, user, book,
                "READING", 0, 10, 0L, ReadingProgressChangedEvent.Kind.CREATED);
        var updated = new ReadingProgressChangedEvent(
                UUID.randomUUID(), Instant.now(), progress, user, book,
                "READING", 10, 20, 1L, ReadingProgressChangedEvent.Kind.UPDATED);
        kafka.send(KafkaTopics.READING_PROGRESS, progress.toString(), created).get(10, TimeUnit.SECONDS);
        kafka.send(KafkaTopics.READING_PROGRESS, progress.toString(), updated).get(10, TimeUnit.SECONDS);
        kafka.send(KafkaTopics.READING_PROGRESS, progress.toString(), updated).get(10, TimeUnit.SECONDS);

        await().atMost(Duration.ofSeconds(30)).untilAsserted(() -> {
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM reading_session_entries WHERE reading_session_id=?",
                    Integer.class,progress)).isEqualTo(2);
            assertThat(jdbc.queryForObject(
                    "SELECT last_revision FROM reading_progress_offsets WHERE aggregate_id=?",
                    Long.class,progress)).isEqualTo(1L);
            assertThat(jdbc.queryForObject(
                    "SELECT count(*) FROM reading_session_entries WHERE event_id=?",
                    Integer.class,updated.eventId())).isEqualTo(1);
        });
    }
}
