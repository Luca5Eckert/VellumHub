package com.vellumhub.e2e.support;

import com.vellumhub.testing.distributed.container.KafkaPgvectorIntegrationTestSupport;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

public abstract class RecommendationE2ETestSupport extends KafkaPgvectorIntegrationTestSupport {


    @DynamicPropertySource
    static void configureDistributedDependencies(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
        registry.add("spring.jpa.database-platform", () -> "org.hibernate.dialect.PostgreSQLDialect");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("spring.flyway.enabled", () -> "true");
        registry.add("spring.flyway.locations", () -> "classpath:recommendation/db/migration");

        for (String stream : new String[]{"book", "reading-progress", "engagement"}) {
            registry.add("app." + stream + ".avro.registry-url", com.vellumhub.testing.distributed.avro.CanonicalWire::url);
        }
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("spring.kafka.admin.fail-fast", () -> "true");
        registry.add("spring.kafka.consumer.auto-offset-reset", () -> "earliest");
        registry.add("spring.kafka.producer.key-serializer", () -> StringSerializer.class.getName());
        registry.add("spring.kafka.producer.value-serializer", () -> com.vellumhub.testing.distributed.avro.CanonicalWire.class.getName());

        registry.add("management.health.kafka.enabled", () -> "false");
        registry.add("jwt.public-key-location", () -> "classpath:security/test-public.pem");
        registry.add("server.port", () -> "0");

        registry.add("catalog-service.ribbon.listOfServers", () -> "http://127.0.0.1:1");
        registry.add("user-service.ribbon.listOfServers", () -> "http://127.0.0.1:1");
        registry.add("engagement-service.ribbon.listOfServers", () -> "http://127.0.0.1:1");
    }
}
