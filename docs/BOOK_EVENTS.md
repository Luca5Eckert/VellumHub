# Catalog Book Events — ECST and Transactional Outbox

Diagrams: [Book → Outbox → Kafka sequence](architecture/flows/book-outbox.md) · [Outbox states](architecture/states/outbox-delivery.md) · [wire format states](architecture/states/event-wire-format.md). Merged code is not proof of a production rollout.

## Overview

Catalog owns Book. Each committed create/update/soft-delete persists one event in the same PostgreSQL transaction using the shared `OutboxWriter`. The existing polling publisher sends to Kafka after commit and sets PUBLISHED only after the broker ACK.

Do not create another Book-specific dispatcher or duplicate the reading-progress Outbox. `JdbcOutboxStore` fences consecutive revisions within a single (aggregate_type, aggregate_id), while other books and Reading Progress continue independently.

## Event contract

- Topic: `book-events`
- Kafka key: `bookId`
- Spring JsonSerializer type alias: `book_changed_event`
- Payload: `BookChangedEvent(eventId, occurredAt, bookId, revision, kind, state)`
- `kind`: CREATED, UPDATED, DELETED, BASELINE.
- `state`: full public snapshot (title, description, releaseYear, coverUrl, author, isbn, pageCount, publisher, genres).
- DELETED has null state; other kinds require a complete snapshot.
- No passwords, tokens, JPA entities, or internal persistence fields.

Revision comes from `Book.@Version` **after** `saveAndFlush`. New aggregates start at revision 0; a migrated Book starts from a BASELINE at its existing revision. Do not mistake aggregate revision for a schema version.

## Producer transaction

All Book mutation paths register their change via `BookChangeWriter`, which isolates application/domain intent from Kafka. On JDBC insert failure, the Book mutation rolls back; on Kafka failure, the committed outbox event remains pending.

Participating paths: create, import ISBN, approve request, update attributes, update/upload cover, soft delete. No-op attribute updates do not generate a new revision. A null genre list means unchanged; an explicitly empty list clears it.

## Consumer projections

- Engagement: maintains only Book identity in BookSnapshot. DELETE marks BookSnapshot inactive instead of deleting a row referenced by ratings, reactions or reading sessions. UPDATE advances checkpoint without materializing unnecessary attributes.
- Recommendation: updates metadata and vector BookFeature. It skips inference when semantic fields have not changed, but recomputes when the embedding is missing.
- Both: `book_event_offsets` row lock and effect share one transaction, ignoring duplicates and rejecting gaps. Recommendation also writes the immutable `eventId` into the existing `processed_events` registry in that transaction; an ID reused for an unapplied aggregate revision is rejected. See [Consumer Idempotency](CONSUMER_IDEMPOTENCY.md).
- On poison messages the dedicated Kafka container retries without skipping to later revisions. This protects order but can halt a partition indefinitely.

## Rollout

1. Provision `book-events` and consumers with `book_changed_event` mapping.
2. Drain old created/updated/deleted-book topics while writers are frozen.
3. Migrate Engagement V7 and Recommendation V3. Deploy new consumers before Catalog producers.
4. Apply Catalog Flyway V3 baseline: snapshots of active books in the existing Outbox.
5. Start writers and monitor backlog/lag/checkpoint convergence.
6. Before upgrading, verify zero pending records on the three retired Book topics with the previous release. This release only consumes ordered snapshots. Keep offsets and retained data for rollback. Reverting the release also requires restoring the prior ACL policy.

Do not rely on cross-topic ordering or modify topic partition count without planning migration.

## HTTP / OpenAPI

HTTP 201, 200 or 204 reflect the local Catalog transaction only. They do not imply that another service has consumed the event. Book's HTTP surface is unchanged and is described in `BookController` OpenAPI annotations; this file documents the Kafka contract separately.

## Observability

- Metrics: `vellumhub.outbox.pending`, `vellumhub.outbox.failed`, `vellumhub.outbox.published`.
- Structured logs: `operation`, `bookId`, `eventId`, `kind`, `revision`, `topic`, `attempt`.
- Use eventId to correlate the Catalog enqueue, broker publish and consumer effect. Do not log raw payloads or cover bytes.

## Constraints and trade-offs

- At-least-once transport, not exactly-once physical delivery.
- More DB writes and storage in exchange for durable publication.
- Cover upload files are outside the PostgreSQL transaction: orphan cleanup is an outstanding operational concern.
- Heavy embedding computation under a consumer transaction can hold its per-book lock; profile and measure before optimizing.
- Purging PUBLISHED rows requires a documented retention policy.
- Canonical consumers keep identity checkpoints ([Consumer Idempotency](CONSUMER_IDEMPOTENCY.md)). Legacy topic handlers stay outside those guarantees until their cutover; exhausted ordered records are quarantined ([Kafka Recovery Runbook](KAFKA_RECOVERY_RUNBOOK.md)).

See `docs/DISTRIBUTED_TESTING.md` for distributed test infrastructure.

## Avro wire format

Book JSON remains the default. The opt-in Avro path uses `book-events.avro`, the shared
`lib/kafka-avro-contracts` generated contract and an isolated producer/decoder. Catalog
Outbox payloads remain JSONB; `wire_format` and `payload_schema_version` are persisted
per row. Historical JSON rows keep their destination after a producer flag change.
Recommendation and Engagement reuse their existing projection/checkpoint transaction.
Reading Progress, Ratings and Reactions have equivalent opt-in Avro paths with their own runbooks.

See [the cutover runbook](BOOK_AVRO_CUTOVER_RUNBOOK.md) for freeze/drain, rollback and
executable acceptance commands. Per-service acceptance, the combined consumer E2E and
the full-stack Kind rehearsal archive evidence against the tested SHA. Check those CI
results before accepting the migration; harness source alone does not establish a
successful rollout. No production rollout is claimed.
