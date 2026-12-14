# HE-C — Maintainable canonical Book projection

Refactor Recommendation's canonical Book event processing to make the projection lifecycle and revision-handling contract easier to review. Preserve current event outcomes and transaction semantics; no new feature or presumed bug.

Scope: ApplyBookEventUseCase and its focused unit/distributed tests. Read BookEventCheckpoint, repository and Kafka contracts as dependencies; do not change schema, Kafka topic, event format, listener acknowledgement policy, transaction boundaries, retry settings or other streams.

Acceptance:
- C-01: a valid next revision updates/deletes the local projection and advances its checkpoint; a baseline seeds only an empty checkpoint according to the existing contract.
- C-02: repeated delivery of an already committed revision yields the existing duplicate outcome and no repeated projection or embedding work.
- C-03: gaps and invalid initial events retain the existing rejection semantics and leave committed state unchanged.
- C-04: projection, processed-event identity and checkpoint retain atomicity on failure, using the existing PostgreSQL transaction.
- C-05: preserve embedding reuse for non-semantic changes and current canonical snapshot semantics; prove applicable unit and distributed cases without weakening gates.

Deliver a focused patch and actual evidence. Do not change legacy listeners, unrelated streams or the delivery contract.
