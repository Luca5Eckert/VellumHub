# Engagement Service

[Architecture card · VH-ENG](../../docs/architecture/services/engagement.md) · [C4 containers](../../docs/architecture/diagrams/c4-containers.md) · [All service codes](../../docs/architecture/services/README.md).

**Current contract:** this is a Resource Server verifying Auth-issued JWTs. Auth, not User, is the identity authority; the repository implementation is not proof of a production rollout.

[![Java](https://img.shields.io/badge/Java-21-orange)](https://openjdk.org/)
[![Spring Boot](https://img.shields.io/badge/Spring%20Boot-3.4.x-green)](https://spring.io/projects/spring-boot)
[![PostgreSQL](https://img.shields.io/badge/PostgreSQL-15-blue)](https://www.postgresql.org/)
[![Kafka](https://img.shields.io/badge/Kafka-producer%20%2F%20consumer-black)](https://kafka.apache.org/)
[![OpenAPI](https://img.shields.io/badge/OpenAPI-Springdoc-brightgreen)](https://springdoc.org/)

The Engagement Service exists to capture what readers do with books: ratings, reactions, and reading-progress history derived from catalog events.

It turns user behavior into durable engagement records and Kafka signals that recommendation can learn from.

## Why This Service Exists

- Own reader feedback such as ratings and reactions.
- Publish recommendation-relevant interaction events.
- Maintain local book snapshots from catalog events.
- Store replicated reading progress history from catalog progress events.
- Use local snapshots for ratings and reactions. The diary checks reading ownership with Catalog.

## What It Owns

| Concern | Owned here |
|---|---|
| Ratings | User rating creation, update, delete, and lookup |
| Reactions | User reaction lifecycle and lookup |
| Book snapshots | Local book copy populated from catalog events |
| Reading history | Reading session/progress entries consumed from Kafka |
| Database | `engagement_db` |
| Engagement events | `engagement.ratings.v1`, `engagement.reactions.v1` |

## What It Does Not Own

- Book source-of-truth data.
- Current reading progress writes.
- User identity or JWT issuing.
- Recommendation ranking or vector learning.

Catalog owns current reading progress. Engagement stores the replicated history/projection that lets interaction workflows avoid synchronous catalog dependency.

## Domain Modules

| Module | Responsibility |
|---|---|
| `rating` | Rating commands, queries, persistence, and rating lifecycle event publication |
| `reaction` | Reaction lifecycle and `engagement.reactions.v1` publication |
| `book_snapshot` | Local copy of catalog book state |
| `reading_session_entry` | Kafka-driven reading progress history entries |

## HTTP API Surface

Base paths:

- `/rating`
- `/reactions`

Representative endpoints:

```http
POST   /rating
GET    /rating/{userId}
GET    /rating/me
PUT    /rating/{ratingId}
DELETE /rating/{ratingId}
GET    /rating/{bookId}

POST   /reactions
PUT    /reactions/{id}
GET    /reactions/{id}
GET    /reactions
```

Reading session entries are currently populated by Kafka consumers, not by a public REST controller.

Through the gateway, engagement routes are exposed under:

```http
/api/v1/engagement/**
```

## Event Contract

Produced topics:

| Topic | Trigger | Current downstream status |
|---|---|---|
| `engagement.ratings.v1` | Rating lifecycle | Ordered Recommendation projection |
| `engagement.reactions.v1` | New or updated reaction | Consumed by `recommendation-service` |

Rating creation carries stars at revision zero. Updates preserve both the previous and resulting values. All changes carry an event ID, aggregate ID, occurrence time and revision.

`engagement.reactions.v1` carries `eventId`, `occurredAt`, `reactionId`, `userId`, `bookId`, `oldTypeReaction`, and `newTypeReaction`. Creation uses `oldTypeReaction = null`; updates preserve both sides of the transition, including same-value updates for auditability.

For field-level semantics and examples, see [Rating Lifecycle Kafka Contracts](../../docs/RATING_EVENT_CONTRACTS.md) and [Reaction Lifecycle Kafka Contracts](../../docs/REACTION_EVENT_CONTRACTS.md).

Consumed topics:

| Topic | Producer | Local use |
|---|---|---|
| `book-events` / `book-events` | Catalog | Apply ordered snapshots and deletions |
| `reading-progress-events` / `reading-progress-events` | Catalog | Apply reading history in revision order |

OrderedKafkaRecovery handles retries and quarantine. KafkaRetryConfig observes diagnostic DLT copies.

## Data Ownership

Primary database: `engagement_db`.

Core persisted concepts:

- ratings;
- reactions;
- book snapshots;
- reading session/progress history entries.

Engagement data is behavioral. It should not become the source of truth for catalog metadata or recommendation vectors.

## Observability and API Docs

| Resource | Path |
|---|---|
| Swagger UI | `/swagger-ui/index.html` |
| OpenAPI JSON | `/v3/api-docs` |
| Health | `/actuator/health` |
| Metrics | `/actuator/metrics` |
| Prometheus | `/actuator/prometheus` |

## Run Locally

Run the following commands from the **repository root**, where the single Maven Wrapper and reactor POM live.

Standalone:

```bash
./mvnw -pl services/engagement-service -am -DskipTests install
./mvnw -f services/engagement-service/pom.xml spring-boot:run
```

Windows PowerShell:

```powershell
.\mvnw.cmd -pl services/engagement-service -am -DskipTests install
.\mvnw.cmd -f services/engagement-service/pom.xml spring-boot:run
```

With Docker Compose from the repository root:

```bash
docker compose up -d engagement-service postgres-engagement kafka
```

## Verify

```powershell
.\mvnw.cmd -pl services/engagement-service -am test
```

For the platform event backbone and known Kafka contract hardening work, see the [root README](../../README.md).

## Replicated reading provenance

`reading_session_entries` is derived history, not the current reading state. Catalog creates
`eventId` and `occurredAt`; consumers persist these as `event_id` and `timestamp`. V5 adds a
nullable event ID and lookup/history indexes. Legacy metadata stays null; processing time
must never substitute for occurrence time. Deploy migrations before the new application.

The [offline exporter](../../training/README.md) labels these records `REPLICATED_HISTORY`
and flags incomplete metadata. It reads current state only from Catalog. Duplicate handling is the
consumers' checkpoint ([ordered consumer](../../docs/architecture/flows/ordered-consumer.md)) and atomic publication is the
Outbox ([Outbox states](../../docs/architecture/states/outbox-delivery.md)); metadata alone provides neither guarantee.


## Ordered Kafka failure recovery

Canonical Book/Reading Progress consumers use bounded retries, service-scoped DLT copies and a persistent PostgreSQL quarantine. Source offsets stay uncommitted when a revision cannot be applied. On recovery, an operator requests original-offset replay and restarts the affected consumer service; the listener marks the quarantine resolved after the record succeeds. Consult [Kafka Recovery Runbook](../../docs/KAFKA_RECOVERY_RUNBOOK.md) for the CLI, audit trail, replay safety and deployment requirements. Legacy DLT replay remains restricted where a stable event identity is unavailable.

## Security

Auth is the only issuer. This service validates RS256 `at+jwt` access tokens locally against `JWT_JWKS_URI` (issuer, audience, `typ`, `kid`; `JWT_CLOCK_SKEW_SECONDS` defaults to 30) and never calls Auth or User per request. Each operation needs an explicit OAuth scope plus the USER/ADMIN role ([scope matrix](../../docs/SECURITY_SCOPES_RBAC.md)); ADMIN never implies scopes. Swagger is opt-in (`VELLUM_DOCS_ENABLED`), and health/Prometheus endpoints must stay on the private network. Request path: [authorization sequence](../../docs/architecture/flows/api-request-authorization.md).

- **Ownership:** ratings and reactions are always written as the JWT `sub`. Reading a private rating or a reaction by ID requires the same subject; foreign or missing records answer an identical 404. `GET /rating/books/{bookId}` is the explicit public-review read (`engagement:read`).
- **Kafka identity:** `engagement_service` reads Book/Progress and produces ratings, reactions and its own retry/DLT topics ([Kafka identities](../../docs/KAFKA_SERVICE_IDENTITIES.md)). Ordered recovery: [sequence](../../docs/architecture/flows/ordered-consumer.md) · [quarantine states](../../docs/architecture/states/kafka-quarantine.md).

## Diário de leitura

1. O Catalog confirma que o usuário autenticado é dono da leitura e informa a quantidade de páginas.
2. O Engagement armazena notas e citações privadas. O histórico intercala essas entradas com o progresso já projetado.
3. A coleção Postman é gerada a partir do OpenAPI. Os testes cobrem isolamento, paginação e escrita antes da projeção.

As rotas abaixo usam o prefixo `/api/v1/engagement` no Gateway.

| Método e rota | Comportamento |
| --- | --- |
| `GET /readings/{readingId}/entries?cursor=&limit=20` | Ordem decrescente por data e identificador. Use `nextCursor` para pedir a página seguinte. |
| `POST /readings/{readingId}/notes` | Cria uma nota (`NOTE`) ou citação (`QUOTE`). |
| `PATCH /readings/{readingId}/notes/{noteId}` | Edita tipo, texto e página. A data de leitura é fixa depois da criação. |
| `DELETE /readings/{readingId}/notes/{noteId}` | Exclui a própria nota ou citação. |

O texto aceita até 2.000 caracteres e não pode estar em branco. A página é opcional.
Ao criar, `readAt` assume o horário atual se omitido. Leituras e notas de terceiros
retornam 404. Entradas legadas podem ter `delta` nulo quando o evento original
não informou a página anterior ao gravar a projeção. Registros antigos sem data
de leitura nem de emissão ficam fora da linha do tempo.

A leitura do diário exige `engagement:read` e as escritas exigem `engagement:write`.
A consulta de propriedade usa o token do usuário e requer também
`catalog:personal:read`. A URL interna do Catalog pode ser configurada com
`APP_READING_DIARY_CATALOG_URL`.

Progresso e nota são operações independentes. Se o progresso for aceito e a nota
falhar, o cliente pode tentar novamente apenas a nota. Se a nota for aceita primeiro,
ela aparece imediatamente e o progresso aparece depois que a projeção processar
o evento. Uma falha do Catalog na verificação de propriedade retorna 503 e
não cria nem altera a nota. Excluir uma nota própria não depende dessa consulta.

Excluir uma leitura no Catalog oculta o diário imediatamente. O Engagement
apaga as entradas, notas e citações daquela leitura ao consumir o evento ordenado.
Abandonar uma leitura preserva seu diário.

### Atividade e estatísticas privadas

Com `engagement:read`, use `GET /me/reading-activity?from=2026-01-01&to=2026-01-31&tz=America/Sao_Paulo`.
As datas são inclusivas, limitadas a 366 dias. Filtros opcionais são `type` (status, NOTE ou QUOTE)
e `bookId`. O cursor ordena por instante e identificador. O total diário cobre todas as entradas
filtradas daquele dia, inclusive quando uma página termina no meio do dia. Até a projeção chegar,
uma nota sem livro conhecido aparece apenas na consulta sem filtro de livro.

`GET /me/reading-stats?period=month&date=2026-01-31&tz=America/Sao_Paulo` aceita month e year.
A série inclui intervalos vazios. A variação é a diferença de páginas contra o período anterior.
A sequência termina na data informada e fica limitada ao período. Contam os deltas assinados de
progresso, inclusive correções e abandonos. Cada conclusão conta uma leitura. O primeiro gênero
em ordem alfabética do último snapshot Avro recebe as páginas para evitar dupla contagem.
Livros anteriores à migração sem atualização aparecem em Sem gênero. Para medir atraso, compare
o instante de emissão com a primeira resposta contendo a revisão projetada em ambiente isolado.
Nenhuma garantia de latência foi medida aqui. Reverter o binário mantém a migração aditiva V15.

### Avaliação por leitura

Use GET ou PUT em `/readings/{readingId}/rating?bookId={bookId}` com o escopo correspondente
de Engagement e `catalog:personal:read`. O Catalog confirma a propriedade e ordena as leituras
antes da transação. GET retorna 204 se ainda não houver nota. PUT substitui estrelas (0 a 5)
e resenha (até 1000 caracteres). A leitura mais recente avaliada determina a nota pública do livro.
O histórico de releituras é privado. A remoção de uma leitura desfaz o vínculo e conserva a nota
do livro como independente. Excluir a avaliação do livro remove seu histórico de avaliações.

A V16 preserva notas anteriores sem inferir uma leitura. O identificador e a versão da avaliação
do livro continuam sendo a única fonte de eventos de preferência. Editar uma leitura anterior
não publica outra preferência. Pausa e abandono mantêm peso zero em Recommendation.
Uma falha ao consultar o Catalog impede a escrita. Em rollback, reverter a aplicação e manter
a tabela e a coluna opcionais até reconciliar o histórico.
