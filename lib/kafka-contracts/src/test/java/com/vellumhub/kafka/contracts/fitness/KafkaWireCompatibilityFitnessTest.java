package com.vellumhub.kafka.contracts.fitness;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

/** AFF-CON-008 checks generated Avro fields, including nullable transitions. */
class KafkaWireCompatibilityFitnessTest {
    @Test
    void reactionHasOneResultAndAnExplicitRevision() {
        var schema = com.vellumhub.kafka.avro.engagement.ReactionChangedEvent.getClassSchema();
        assertNull(schema.getField("typeReaction"));
        assertNotNull(schema.getField("newTypeReaction"));
        assertNotNull(schema.getField("revision"));
        assertTrue(schema.getField("oldTypeReaction").schema().isNullable());
    }
}
