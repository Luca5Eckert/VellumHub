# Kafka and Registry startup

Use an isolated broker and an empty Registry for the first installation. Reusing a topic with historical JSON bytes can block its partition. Keep the broker, database and Registry snapshots together for rollback. Verify external producers and readers before reusing any existing installation.

### Before reusing infrastructure

Inventory external writers, readers, groups, retained records and Registry
subjects with the environment owner. On the local Compose stack inspect

```sh
docker compose exec -T kafka kafka-topics --bootstrap-server kafka:29092 --list --exclude-internal
docker compose exec -T kafka kafka-consumer-groups --bootstrap-server kafka:29092 --list
curl -fsS http://127.0.0.1:18081/apis/ccompat/v7/subjects
```

An empty inventory cannot rule out offline clients. Stop if ownership, history
or compatibility is unknown. Use a separate installation for the
[recovery drill](OBSERVABILITY.md#ci-proof-and-failure-boundaries). The drill
does not authorize a reset or replacement of an existing environment.

## Compose

Follow the [application setup](../README.md) for environment variables and signing keys. Set a random `REGISTRY_DB_PASSWORD` in the local environment. From the repository root run

```sh
docker compose config --quiet
docker compose up -d --build
docker compose logs registry-bootstrap
python3 tools/schema_registry/registry_gate.py verify
```

The bootstrap waits for Apicurio, publishes the [manifest](../infra/schema-registry/contracts.json), checks compatibility, versions and IDs, and tests v2 candidates. A failed check blocks all four Kafka applications. Inspect SQL and Registry logs, correct the problem and rerun Compose. Keep the unauthenticated API bound to loopback. Never point the negative gate at a shared Registry.

## Local Kind

Provision the application secrets and image tags described in the [Kubernetes guide](../deploy/kubernetes/README.md). Create `schema-registry-db` in `vellumhub` with keys `username`, `password` and `url` (`jdbc:postgresql://registry-postgres:5432/registrydb`). The [full-stack workflow](../.github/workflows/kubernetes-m18-full-stack.yml) shows disposable setup.

```sh
python3 tools/schema_registry/kind_bundle.py --check
kubectl apply -k deploy/kubernetes/overlays/local
kubectl -n vellumhub rollout status deployment/schema-registry --timeout=8m
kubectl -n vellumhub logs deployment/schema-registry -c contracts
```

The Registry pod becomes Ready after contract verification. Kafka applications wait for its Service. After changing schemas, fixtures or the bootstrap, regenerate the mounted files with `python3 tools/schema_registry/kind_bundle.py` and review the diff. The pinned staging rehearsal exercises a previously published image set. It cannot certify a new image build.

## Delivery

| Topic | Key | Avro records |
|---|---|---|
| book-events | bookId | [BookChangedEvent](../lib/kafka-contracts/src/main/avro/BookChangedEvent.avsc) |
| reading-progress-events | bookProgressId | [ReadingProgressChangedEvent](../lib/kafka-contracts/src/main/avro/ReadingProgressChangedEvent.avsc) |
| engagement.ratings.v1 | userId | [Rating lifecycle](RATING_EVENT_CONTRACTS.md) |
| engagement.reactions.v1 | userId | [Reaction transitions](REACTION_EVENT_CONTRACTS.md) |
| user-preference-events | userId | [UserPreferenceChangedEvent](../lib/kafka-contracts/src/main/avro/UserPreferenceChangedEvent.avsc) |

```mermaid
sequenceDiagram
    participant D as Domain and SQL
    participant O as Dispatcher
    participant R as Registry
    participant K as Kafka
    participant C as Consumer and SQL
    D->>D: Commit state and outbox row together
    O->>D: Claim next eligible revision
    O->>R: Resolve approved writer schema on cache miss
    alt Lookup or publish fails
        O->>D: Schedule retry with same event ID
    else Writer ready
        O->>K: Publish keyed Avro frame
        K-->>O: ACK
        O->>D: Complete delivery
        K->>C: Original bytes
        C->>R: Resolve schema ID on cache miss
        alt Valid successor or duplicate
            C->>C: Commit projection and checkpoint or skip duplicate
            C->>K: Commit offset
        else Repeated failure
            C->>K: Diagnostic DLT copy
            C->>C: Quarantine and pause partition
            K->>C: Replay original offset after operator resume
        end
    end
```

## Upgrade and recovery

Stop old writers and drain pending preferences without a stream revision before migration. Apply incremental Flyway migrations. Catalog and Engagement preserve JSONB and `payload_schema_version` while removing transport routing. User rejects an unversioned pending row. Engagement removes a redundant reaction alias only when it agrees with the canonical value. Conflicting pending rows stop the migration. Reconcile historical projections before accepting traffic. For rollback, stop new writers and restore consistent snapshots with the previous images. Never delete volumes as a startup step.

During a Registry outage cached IDs can continue working. Cold lookups must fail. Inspect pending counts, oldest age, attempts and consumer lag, restore the original Registry database and verify IDs before resuming. Reconcile event IDs and checkpoints after retry. Use [ordered recovery](KAFKA_RECOVERY_RUNBOOK.md) for blocked partitions and [broker ACLs](KAFKA_SERVICE_IDENTITIES.md) for access failures.
