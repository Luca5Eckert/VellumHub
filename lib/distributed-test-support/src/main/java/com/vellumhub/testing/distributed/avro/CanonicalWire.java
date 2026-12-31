package com.vellumhub.testing.distributed.avro;

import com.vellumhub.kafka.avro.*;
import com.vellumhub.kafka.contracts.KafkaTopics;
import com.vellumhub.kafka.contracts.book.BookChangedEvent;
import com.vellumhub.kafka.contracts.readingprogress.ReadingProgressChangedEvent;
import io.confluent.kafka.serializers.KafkaAvroSerializer;
import io.confluent.kafka.serializers.KafkaAvroDeserializer;
import java.util.Map;
import org.apache.kafka.common.serialization.Serializer;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;

/** One disposable Registry per test JVM. Never contacts a configured external broker. */
public final class CanonicalWire implements Serializer<Object> {
    private static final class Registry {
        static final String URL = start();
        private static String start() {
            var registry = new GenericContainer<>("apicurio/apicurio-registry:3.1.7")
                    .withExposedPorts(8080)
                    .waitingFor(Wait.forHttp("/apis/ccompat/v7/subjects").forStatusCode(200));
            registry.start();
            String url = BookAvroFixture.registryUrl(registry);
            try (var client = new io.confluent.kafka.schemaregistry.client.CachedSchemaRegistryClient(url, 100)) {
                for (String name : new String[]{"BookChangedEvent", "ReadingProgressChangedEvent",
                        "RatingCreatedEvent", "RatingUpdatedEvent", "RatingDeletedEvent", "RatingBaselineEvent",
                        "ReactionChangedEvent", "ReactionBaselineEvent", "UserPreferenceChangedEvent"}) {
                    String topic = name.startsWith("Rating") ? KafkaTopics.ENGAGEMENT_RATINGS :
                            name.startsWith("Reaction") ? KafkaTopics.ENGAGEMENT_REACTIONS :
                            name.startsWith("Reading") ? KafkaTopics.READING_PROGRESS :
                            name.startsWith("Book") ? KafkaTopics.BOOK_EVENTS : KafkaTopics.USER_PREFERENCE_EVENTS;
                    try (var file = CanonicalWire.class.getResourceAsStream("/" + name + ".avsc")) {
                        var schema = new org.apache.avro.Schema.Parser().parse(file);
                        client.register(topic + "-" + schema.getFullName(),
                                new io.confluent.kafka.schemaregistry.avro.AvroSchema(schema));
                    }
                }
                return url;
            } catch (Exception problem) {
                throw new IllegalStateException("Cannot prepare test Registry", problem);
            }
        }
    }
    public static String url() { return Registry.URL; }

    private final KafkaAvroSerializer writer = new KafkaAvroSerializer();
    public CanonicalWire() {
        writer.configure(Map.of("schema.registry.url", url(), "auto.register.schemas", false,
                "use.latest.version", true, "latest.compatibility.strict", true,
                "avro.remove.java.properties", true, "value.subject.name.strategy",
                "io.confluent.kafka.serializers.subject.TopicRecordNameStrategy"), false);
    }

    @Override public byte[] serialize(String topic, Object value) {
        if (value instanceof BookChangedEvent book) return writer.serialize(topic, BookAvroMapper.toAvro(book));
        if (value instanceof ReadingProgressChangedEvent progress)
            return writer.serialize(topic, ReadingProgressAvroMapper.toAvro(progress));
        return writer.serialize(topic, EngagementAvroMapper.toAvro(value));
    }
    @Override public void close() { writer.close(); }

    public static String decoded(String topic, byte[] value) {
        try (var reader = new KafkaAvroDeserializer()) {
            reader.configure(Map.of("schema.registry.url", url()), false);
            return reader.deserialize(topic, value).toString().replace(": ", ":");
        }
    }
}
