# Reaction lifecycle

Engagement publishes [ReactionChangedEvent](../lib/kafka-contracts/src/main/avro/ReactionChangedEvent.avsc) to `engagement.reactions.v1` keyed by user ID. [ReactionBaselineEvent](../lib/kafka-contracts/src/main/avro/ReactionBaselineEvent.avsc) establishes an initial checkpoint without changing a profile weight.

## Payload

The enriched payload contains:

| Field | Type | Meaning |
|---|---|---|
| `eventId` | UUID | Unique identifier for this event occurrence |
| `occurredAt` | Instant | Time when the reaction mutation occurred |
| `reactionId` | Long | Source reaction identifier in Engagement |
| `userId` | UUID | User that owns the reaction |
| `bookId` | UUID | Book related to the reaction |
| `oldTypeReaction` | String, nullable | Previous reaction type; `null` for creation |
| `newTypeReaction` | String | Resulting reaction type |
| `revision` | Long | Monotonic version per reaction |

Recommendation applies the full resulting weight on creation. An update applies the difference between new and old weights, so equal values cause no drift. Redelivery preserves identity, time and revision. See [checkpoint handling](CONSUMER_IDEMPOTENCY.md).
