# Observability Stack

VellumHub ships a local observability profile for development. It collects application metrics, container logs, and OTLP traces without depending on external infrastructure.

## Start The Stack

Render the Compose model before starting it:

```bash
docker compose --profile observability config

```

Start the default application stack plus observability services:

```bash
docker compose --profile observability up -d --build
```

Stop the stack:

```bash
docker compose --profile observability down
```

## Validate The Local Stack

After startup and at least one Prometheus scrape, run:

```bash
python3 infra/scripts/validation/verify-observability.py
```

The verifier checks the five observability components, successful Prometheus
scrapes, recent application logs in Loki, and Grafana provisioning. It also sends
an unauthenticated request to a protected Gateway route with a unique trace ID
and requires both the trace in Tempo and the HTTP 401 counter increase in
Prometheus. It reports failed checks with a nonzero exit status.

For a partial development stack, pass the running applications explicitly:

```bash
python3 infra/scripts/validation/verify-observability.py \
  --services auth-service gateway-service user-service
```

Logs are checked over the previous 30 minutes by default. Use
`--lookback-minutes` if the selected services have had little recent activity.
The Grafana checks use the local Compose credentials unless `GRAFANA_USER`
and `GRAFANA_PASSWORD` are supplied in the process environment.

If Loki is ready but Alloy reports retries, check disk capacity and
`loki_ingester_wal_disk_usage_percent`. Loki can reject new writes when the WAL
volume crosses its disk threshold. In proxied development environments, Alloy
uses direct connections to its Compose peers Loki and Tempo.

## Local Endpoints

| Component | URL | Notes |
|---|---|---|
| Grafana | `http://localhost:3002` | Login with `admin` / `admin` locally. |
| Prometheus | `http://localhost:9090` | Scrapes Auth, Gateway, User, Catalog, Engagement, and Recommendation. |
| Loki | `http://localhost:3100` | Receives Docker container logs through Alloy. |
| Tempo | `http://localhost:3200` | Stores traces sent through Alloy OTLP receivers. |
| Alloy | `http://localhost:12345` | Collector UI and pipeline status. |
| Kafka UI | `http://localhost:8090` | Topic and consumer-group inspection. |

Grafana datasources are provisioned from `infra/observability/grafana/provisioning/datasources/datasources.yml`:

- `Prometheus`
- `Loki`
- `Tempo`

## Dashboards

Grafana dashboards are provisioned automatically from `infra/observability/grafana/provisioning/dashboards/`.

Provisioned dashboards:

- `VellumHub Overview`
- `Gateway and HTTP`
- `Services JVM and DB`
- `Kafka Flow`
- `Recommendation Health`

The dashboards are versioned definitions; provisioning and ingestion must be checked in each environment. The dashboards use the provisioned `Prometheus`, `Loki`, and `Tempo` datasources. Panels based on custom Kafka and business metrics remain No data until local traffic emits those series. Missing series must not be interpreted as zero errors, zero lag, or a healthy service. The popularity-fallback series is omitted because no corresponding counter is implemented.

Validate dashboards locally:

```bash
docker compose --profile observability up -d grafana prometheus loki tempo alloy
curl -u admin:admin http://localhost:3002/api/search?folderIds=0
```

Open `http://localhost:3002/dashboards` and select the `VellumHub` folder.

## Metrics

Prometheus scrapes these targets on the Docker network:

- `gateway-service:8080/actuator/prometheus`
- `user-service:8080/actuator/prometheus`
- `catalog-service:8080/actuator/prometheus`
- `engagement-service:8080/actuator/prometheus`
- `recommendation-service:8080/actuator/prometheus`

Validate target health in Prometheus:

1. Open `http://localhost:9090/targets`.
2. Confirm the jobs `gateway-service`, `user-service`, `catalog-service`, `engagement-service`, and `recommendation-service` are present.
3. When the application services are healthy, each target should show `UP`.

### Custom Kafka And Business Metrics

Custom Micrometer metrics are emitted by `user-service`, `catalog-service`, `engagement-service`, and `recommendation-service`. Micrometer dotted names are exported by Prometheus with underscores and counter suffixes.

Kafka metrics:

- `vellumhub_kafka_events_published_total`
- `vellumhub_kafka_events_publish_failed_total`
- `vellumhub_kafka_events_consumed_total`
- `vellumhub_kafka_events_consume_failed_total`
- `vellumhub_kafka_event_processing_duration_seconds_count`
- `vellumhub_kafka_event_processing_duration_seconds_sum`
- `vellumhub_kafka_dlt_events_total`

Business metrics:

- `vellumhub_users_total` (`operation=user_registration|admin_user_creation`)
- `vellumhub_books_total` (`operation=book_creation`)
- `vellumhub_books_updated_total`
- `vellumhub_books_deleted_total`
- `vellumhub_reading_progress_updated_total`
- `vellumhub_ratings_total` (`operation=rating_creation`)
- `vellumhub_reactions_changed_total`
- `vellumhub_recommendations_requested_total`
- `vellumhub_recommendations_generated_total`
- `vellumhub_recommendation_empty_results_total`
- `vellumhub_recommendation_generation_duration_seconds_count`
- `vellumhub_recommendation_generation_duration_seconds_sum`

Prometheus reserves metric-family names ending in `_created`, so Micrometer counters named `vellumhub.users.created`, `vellumhub.books.created`, and `vellumhub.ratings.created` export without that reserved suffix. Use the `operation` label to distinguish the creation flows.

Custom metric labels are intentionally low-cardinality. The `service` label comes from each service's `management.metrics.tags.service` configuration. Kafka metrics also use `topic`, `event_type`, `consumer_group`, and `result` where applicable. Business metrics use `operation` and `result`.

Useful Prometheus API checks after generating local traffic:

```bash
curl "http://localhost:9090/api/v1/query?query=vellumhub_kafka_events_published_total"
curl "http://localhost:9090/api/v1/query?query=vellumhub_kafka_dlt_events_total"
curl "http://localhost:9090/api/v1/query?query=vellumhub_recommendations_generated_total"
curl "http://localhost:9090/api/v1/query?query=vellumhub_recommendation_generation_duration_seconds_count"
```

HTTP request histogram buckets are enabled in the five instrumented services for p95/p99 panels and the gateway latency alert. The recommendation-generation timer also exports histogram buckets. Percentile panels require `_bucket` series and never substitute a maximum for a percentile. After generating traffic, verify `http_server_requests_seconds_bucket` and `vellumhub_recommendation_generation_duration_seconds_bucket` in Prometheus; configuration alone does not prove ingestion.

## Alerts

Initial alert rules are versioned in `infra/observability/prometheus/rules/vellumhub-alerts.yml` and loaded by Prometheus through `rule_files`.

The initial rules are conservative local-development defaults:

- `GatewayUnavailable` (`P1`)
- `GatewayHigh5xxRate` (`P1`)
- `GatewayHighP95Latency` (`P2`)
- `PrometheusTargetDown` (`P2`)
- `HikariPendingConnections` (`P2`)
- `JvmHeapNearLimit` (`P3`)
- `KafkaDltEventsDetected` (`P1`)
- `KafkaConsumerLagHigh` (`P2`)
- `KafkaPublishFailures` (`P2`)
- `RecommendationEmptyResultsHigh` (`P2`)

Validate alert rules locally:

```bash
docker compose --profile observability config
curl http://localhost:9090/api/v1/rules
curl http://localhost:9090/alerts
```

Each alert annotation points to [OBSERVABILITY_RUNBOOKS.md](OBSERVABILITY_RUNBOOKS.md). Custom-metric alerts remain inactive until local traffic emits the relevant series.

## Logs

The five Java services emit structured JSON console logs. Alloy discovers Docker containers, keeps only VellumHub application services, extracts low-cardinality labels, and sends logs to Loki.

Loki labels are intentionally limited to:

- `service`
- `level`
- `environment`

Useful Grafana Explore queries:

```logql
{service="gateway-service"}
```

```logql
{service="catalog-service", level="ERROR"}
```

```logql
{environment="local"} |= "DLT"
```

Dead Letter Topic logs include topic names, exception message, and payload byte length. They do not print raw Kafka payloads by default.

## Traces

The five Java service images include the OpenTelemetry Java Agent `v2.28.1`. Docker Compose enables the agent through `JAVA_TOOL_OPTIONS` while preserving the existing heap flags.

Each service sets:

- `OTEL_SERVICE_NAME` to the Docker service name.
- `OTEL_RESOURCE_ATTRIBUTES=service.namespace=vellumhub,deployment.environment=local`.
- `OTEL_EXPORTER_OTLP_ENDPOINT=http://alloy:4318`.
- `OTEL_EXPORTER_OTLP_PROTOCOL=http/protobuf`.
- `OTEL_METRICS_EXPORTER=none`.
- `OTEL_LOGS_EXPORTER=none`.
- `OTEL_TRACES_SAMPLER=parentbased_traceidratio`.
- `OTEL_TRACES_SAMPLER_ARG=1.0`.

Metrics and logs export through the OpenTelemetry agent is intentionally disabled. Prometheus/Micrometer remains the metrics path, and structured Docker logs continue to flow through Alloy to Loki.

Services running inside Docker send OTLP to Alloy:

- `http://alloy:4318` for OTLP HTTP
- `alloy:4317` for OTLP gRPC

Alloy forwards traces to Tempo over OTLP gRPC. Grafana provisions Tempo as the `Tempo` datasource.

To generate a minimal gateway span:

```bash
curl http://localhost:8080/actuator/health
```

To generate a cross-service trace, register an identity in Auth (local Compose enables registration); Auth then provisions the profile in User. Gateway routes under `/api/v1/**` require an Auth access token ([authorization sequence](architecture/flows/api-request-authorization.md)).

```bash
curl -X POST http://localhost:9000/v1/identity/register \
  -H "Content-Type: application/json" \
  -d '{"name":"OTel Local","email":"otel-local@example.com","password":"StrongPass123!"}'
```

Then open Grafana Explore at `http://localhost:3002`, select `Tempo`, and search by service name such as `gateway-service` or `catalog-service`. Tempo can also be queried directly:

```bash
curl "http://localhost:3200/api/search?tags=service.name%3Dgateway-service&limit=20"
```

HTTP server/client spans and JDBC spans are expected when the Java agent supports the Spring, Reactor Netty, servlet, JDBC, Hikari, and PostgreSQL versions in the running service. Kafka producer-to-consumer correlation is best-effort with automatic instrumentation; if a Kafka flow appears as separate traces, keep that as a follow-up for manual propagation or targeted Kafka instrumentation.

## Sensitive Data Checks

When validating logs, avoid relying on visual spot checks only. Search representative service logs for common sensitive terms after generating traffic:

```bash
docker compose logs gateway-service user-service catalog-service engagement-service recommendation-service
```

Alloy forwards log bodies without redaction. JSON formatting and low-cardinality labels do not guarantee sensitive-data removal. The following are application logging requirements; verify them against representative logs:

- no complete JWT values;
- no passwords or secrets;
- no raw Kafka DLT payloads;
- event logs identify topic, event type, operation, user/book IDs, and counts rather than full payload objects.

## Configuration Files

| File | Purpose |
|---|---|
| `infra/observability/prometheus/prometheus.yml` | Prometheus scrape jobs. |
| `infra/observability/prometheus/rules/vellumhub-alerts.yml` | Initial local alert rules. |
| `infra/observability/grafana/provisioning/datasources/datasources.yml` | Grafana datasource provisioning. |
| `infra/observability/grafana/provisioning/dashboards/dashboards.yml` | Grafana dashboard provider. |
| `infra/observability/grafana/provisioning/dashboards/json/*.json` | Provisioned Grafana dashboards. |
| `infra/observability/loki/loki.yml` | Local single-node Loki storage. |
| `infra/observability/tempo/tempo.yml` | Local Tempo trace storage and OTLP receiver config. |
| `infra/observability/alloy/config.alloy` | Docker log collection, Loki forwarding, and OTLP-to-Tempo forwarding. |
| `docs/OBSERVABILITY_RUNBOOKS.md` | Operational investigation guides linked from alerts. |

There are no manual domain spans; metrics use Prometheus/Micrometer.

## OBS-09 acceptance

Use a quiet, disposable Compose project prepared per the root README. The
overlay enables two targeted DEBUG loggers for this exercise. Use synthetic
data only. Never copy request bodies, headers or raw logs into evidence.

```bash
docker compose -f compose.yaml -f infra/compose/observability-proof.yaml --profile observability up -d --build
python3 infra/scripts/validation/verify-observability.py --e2e --timeout 600
```

Wait for READY. Using Postman's Catalog request with a synthetic ADMIN and
`catalog:write`, POST one valid book to `/api/v1/catalog/books` (201) or PUT
an existing fixture to `/api/v1/catalog/books/{id}`. The check takes a counter
baseline, then requires an increase, a new projection log and its Tempo trace.
The canonical Avro listener logs the projection at DEBUG in this overlay.
Set `OBS_BOOK_EVENT_ID` when the ID is known in advance to reject unrelated
projections. The CI workflow always supplies this ID.
The HTTP probe independently checks a 401, a counter increase and the same
trace ID in Gateway logs and Tempo. Prometheus UP for the exact internal URL
is the Docker-network actuator check. A partial run cannot pass acceptance.

For each additional scenario below, isolate one operation per window. Compare
the named counter before and after two scrapes, inspect Loki with
`{service="<service>"} |= "<trace_id>"` and open the ID in Tempo. For HTTP,
send a new sampled W3C traceparent per request. For Kafka, inspect producer and
consumer spans and links. Record split traces separately and inspect agent
propagation and outbox header restoration before claiming a continuous trace.

| Action | Service | Prometheus counter | Grafana / runbook signal |
|---|---|---|---|
| Protected profile without credentials | gateway-service | http_server_requests_seconds_count{status="401"} | Gateway HTTP / GatewayUnavailable |
| Register user | user-service | vellumhub_users_total | Overview / PrometheusTargetDown |
| Create or update book | catalog-service | vellumhub_books_total or vellumhub_books_updated_total | Overview / KafkaPublishFailures |
| Update reading progress | catalog-service | vellumhub_reading_progress_updated_total | Overview / KafkaPublishFailures |
| Rate a book | engagement-service | vellumhub_ratings_total | Overview / KafkaPublishFailures |
| Change reaction | engagement-service | vellumhub_reactions_changed_total | Overview / KafkaPublishFailures |
| Consume Book change | recommendation-service | vellumhub_kafka_events_consumed_total{topic="book-events"} | Kafka Flow / KafkaConsumerLagHigh |
| Request recommendations | recommendation-service | vellumhub_recommendations_requested_total | Recommendation Health / RecommendationEmptyResultsHigh |
| Controlled quarantine on isolated fixture only | recommendation-service | vellumhub_kafka_dlt_events_total | Kafka Flow / KafkaDltEventsDetected |

Use the [alert guides](OBSERVABILITY_RUNBOOKS.md) and [ordered recovery procedure](KAFKA_RECOVERY_RUNBOOK.md).
Skip DLT injection without an isolated fixture. Record SHA, UTC window, action,
HTTP status, counter delta, trace IDs, dashboard and PASS/FAIL/NOT RUN per row.
Missing logs or absent series are gaps. Check label keys for IDs and inspect
redaction locally. Stop on suspected secrets. Restore normal logging by running
the base Compose up command without the proof overlay.

### CI proof and failure boundaries

The [Compose workflow](../.github/workflows/observability-proof.yml) checks for
an empty broker and Registry on a disposable runner before bootstrap. It waits
for READY and zero Catalog backlog, stops Apicurio before the first Book write,
then inserts a synthetic JSONB row in the Catalog outbox. JSONB is local SQL
storage. The real relay serializes the event as Avro for Kafka.

The [recovery probe](../infra/scripts/validation/registry_recovery.py) requires
one unpublished row, a failed attempt and one pending event while Apicurio is
offline. After restart with the same PostgreSQL volume, the same ID must have
at least two attempts, a publication timestamp, one successful publish and zero
backlog. Missing metrics fail the check. Recommendation must apply that event
and expose its trace in Tempo. This exercises a cold lookup. A warm writer can
continue using cached IDs during an outage.

The workflow also runs the PKCE business harness for registration, authenticated
reads, scope denial and private list creation, retrieval and deletion. Those
status and persistence checks do not prove telemetry for each action. The
Gateway 401 and Book projection are separate traces. The Catalog relay runs
after commit and cannot reconstruct the original HTTP parent from this fixture.
To test continuity, persist W3C context with a real Catalog mutation, restore it
on the relay and verify the producer and consumer parent or link in Tempo.
Keep the other rows above as separate manual evidence.
