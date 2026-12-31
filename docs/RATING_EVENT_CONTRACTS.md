# Rating lifecycle facts

Engagement commits each rating and its outbox row together. The dispatcher
publishes Avro to `engagement.ratings.v1`. The aggregate is the rating. Preserve the event ID,
occurrence time, rating ID, user ID, book ID and revision on retries.

| Fact | Meaning |
|---|---|
| [RatingCreatedEvent](../lib/kafka-contracts/src/main/avro/RatingCreatedEvent.avsc) | Revision zero carries the initial stars. Zero stars is a real score. |
| [RatingUpdatedEvent](../lib/kafka-contracts/src/main/avro/RatingUpdatedEvent.avsc) | Previous and resulting stars plus the review change indicator. |
| [RatingDeletedEvent](../lib/kafka-contracts/src/main/avro/RatingDeletedEvent.avsc) | Removal of the prior rating contribution. |
| [RatingBaselineEvent](../lib/kafka-contracts/src/main/avro/RatingBaselineEvent.avsc) | Initial checkpoint for a pre-existing aggregate. |

Recommendation applies the profile delta and records identity and revision
in one transaction. An identical redelivery has no second effect. Gaps and
collisions follow [ordered recovery](KAFKA_RECOVERY_RUNBOOK.md). To inspect
the persisted facts see the [contracts](../lib/kafka-contracts/src/main/java/com/vellumhub/kafka/contracts/engagement)
and [Avro definitions](../lib/kafka-contracts/src/main/avro).
