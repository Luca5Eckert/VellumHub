package com.vellumhub.catalog_service.module.book.infrastructure.producer;

import com.vellumhub.catalog_service.module.outbox.application.model.OutboxRecord;
import com.vellumhub.catalog_service.module.outbox.infrastructure.kafka.KafkaOutboxTransport;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.kafka.contracts.book.BookChangedEvent;
import com.vellumhub.testing.distributed.container.KafkaIntegrationTestSupport;
import com.vellumhub.testing.distributed.fixture.BookEventFixtures;
import com.vellumhub.testing.distributed.kafka.KafkaProbe;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.common.serialization.StringSerializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.serializer.JsonSerializer;

import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@Tag("distributed")
class KafkaBookEventProducerDistributedTest extends KafkaIntegrationTestSupport {

    private DefaultKafkaProducerFactory<String, Object> producerFactory;
    private KafkaOutboxTransport producer;

    @BeforeEach
    void setUp() {
        producerFactory = new DefaultKafkaProducerFactory<>(producerProperties());
        KafkaTemplate<String, Object> kafkaTemplate = new KafkaTemplate<>(producerFactory);
        producer = new KafkaOutboxTransport(
                    new com.vellumhub.catalog_service.module.outbox.infrastructure.kafka.BookAvroPublisher(kafkaTemplate.getProducerFactory(), com.vellumhub.testing.distributed.avro.CanonicalWire.url()),
                    new com.vellumhub.catalog_service.module.outbox.infrastructure.kafka.ReadingProgressAvroPublisher(kafkaTemplate.getProducerFactory(), com.vellumhub.testing.distributed.avro.CanonicalWire.url()));
    }

    @AfterEach
    void tearDown() {
        producerFactory.destroy();
    }

    @Test
    void publishesCreateBookContractWithProductionProducerIntoRealKafka() throws Exception {
        UUID bookId = UUID.randomUUID();
        BookChangedEvent event = BookEventFixtures.createdBook(bookId);

        try (KafkaProbe probe = KafkaProbe.subscribe(
                KAFKA.getBootstrapServers(),
                KafkaTopics.BOOK_EVENTS,
                "catalog-book-events"
        )) {
            producer.send(new OutboxRecord(event.eventId(), UUID.randomUUID(), "BookChangedEvent",
                    KafkaTopics.BOOK_EVENTS, bookId.toString(),
                    JsonMapper.builder().findAndAddModules().build().writeValueAsString(event), 0))
                    .get(10, java.util.concurrent.TimeUnit.SECONDS);

            ConsumerRecord<String, byte[]> record = probe.awaitRecord(
                    KafkaTopics.BOOK_EVENTS,
                    bookId.toString(),
                    ASYNC_TIMEOUT,
                    ASYNC_POLL_INTERVAL
            );

            assertThat(record.topic()).isEqualTo(KafkaTopics.BOOK_EVENTS);
            assertThat(record.key()).isEqualTo(bookId.toString());
            assertThat(com.vellumhub.testing.distributed.avro.CanonicalWire.decoded(record.topic(), record.value()))
                    .contains(bookId.toString())
                    .contains(event.state().title());
            assertThat(record.value()[0]).isZero();
        }
    }

    private Map<String, Object> producerProperties() {
        Map<String, Object> properties = new HashMap<>();
        properties.put(ProducerConfig.BOOTSTRAP_SERVERS_CONFIG, KAFKA.getBootstrapServers());
        properties.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        properties.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, JsonSerializer.class);
        properties.put("spring.json.add.type.headers", true);
        properties.put(
                "spring.json.type.mapping",
                "book_changed_event:com.vellumhub.kafka.contracts.book.BookChangedEvent"
        );
        return properties;
    }
}
