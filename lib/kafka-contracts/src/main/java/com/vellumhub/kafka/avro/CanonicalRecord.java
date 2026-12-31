package com.vellumhub.kafka.avro;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.avro.specific.SpecificRecord;
import org.apache.kafka.clients.producer.ProducerRecord;

/** Preserve diagnostic identity even when Registry lookup fails during consumption. */
public final class CanonicalRecord {
    private CanonicalRecord() {}

    public static ProducerRecord<String, Object> of(String topic, String key, SpecificRecord event) {
        int field = event.getSchema().getField("eventId").pos();
        UUID id = UUID.fromString(event.get(field).toString());
        var record = new ProducerRecord<String, Object>(topic, key, event);
        record.headers().add("x-vellum-event-id", id.toString().getBytes(StandardCharsets.US_ASCII));
        return record;
    }
}
