# Engagement — durable domain facts

Diagrams: [ordered consumer](architecture/flows/ordered-consumer.md) · [Outbox states](architecture/states/outbox-delivery.md).

The Engagement bounded context owns Rating and Reaction mutations. Published events are **facts in past tense**, not commands to update Recommendation. Type names: `RatingCreatedEvent`, `RatingUpdatedEvent`, `RatingDeletedEvent`, and `ReactionChangedEvent` (creation means oldTypeReaction=null). Baseline records are *technical migration checkpoints*, not user interactions.

| Stream | Kafka key | Revision identity | Consumers |
| --- | --- | --- | --- |
| `engagement.ratings.v1` | userId | RATING + ratingId | Recommendation UserProfile |
| `engagement.reactions.v1` | userId | REACTION + reactionId | Recommendation UserProfile |

Every live fact contains immutable eventId, occurredAt, the persisted aggregate ID, userId, bookId and optimistic revision. Rating updates carry old/new stars; Reaction transitions carry old/new reaction types.

## Delivery and consumption

- Business state and an Outbox JSONB row commit in the same PostgreSQL transaction. The asynchronous publisher may resend a fact if an ACK was received but the status update was interrupted.
- Claim rows with `SKIP LOCKED`, short leases, token fencing and predecessor revision checks. Mark PUBLISHED **only** after a broker ACK. Broker outages keep events durable, with retry and lastError.
- Recommendation persists `processed_engagement_events` and per-aggregate `engagement_event_offsets` within the UserProfile transaction. Already-applied revisions are no-ops; reusing an event ID on an unapplied revision fails the transaction instead of silently acknowledging it. Missing BookFeature is a retryable error, not a successful skip. See [Consumer Idempotency](CONSUMER_IDEMPOTENCY.md).
- New aggregates start at revision 0; preexisting aggregates receive migration-only RatingBaselineEvent/ReactionBaselineEvent at their persisted revision. Baselines only set checkpoints and **do not** reapply historic weights.
- Kafka key userId preserves order *within each topic*, not a global order across rating and reaction topics. `UserProfile.@Version` guards concurrent updates across partitions.
- Strict retry favors ordering over liveness; poison messages can block a partition. Exhausted ordered records are quarantined and resumed from the original offset ([Kafka Recovery Runbook](KAFKA_RECOVERY_RUNBOOK.md)).


See [rating schemas](RATING_EVENT_CONTRACTS.md), [reaction schemas](REACTION_EVENT_CONTRACTS.md) and [startup](KAFKA_STARTUP.md).
