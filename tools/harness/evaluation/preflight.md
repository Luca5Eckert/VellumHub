# HE-02 preflight — 2026-12-12 BRT

Base: [892c9563e29ed5dd16b05157de1b749ec86115dc](https://github.com/Luca5Eckert/VellumHub/tree/892c9563e29ed5dd16b05157de1b749ec86115dc). GitHub branches/main API returned this exact head and tree 542fadc4b11904babdf6ad4d1ec552d911f02a0e; matches issue #392. The remote feature branch was created from this SHA. No user working tree was touched. The initial attempt could not create a local checkout. See Cloud baseline retry below for the subsequent execution.

Observed in the execution container:
```
$ command -v git java mvn python docker gh
/usr/bin/git
/usr/bin/java
/opt/pyvenv/bin/python
$ java -version
openjdk version "21.0.12.1" 2026-08-18
OpenJDK Runtime Environment (build 21.0.12.1+1-1-deb13u1-Debian)
$ python --version
Python 3.13.5
$ git ls-remote https://github.com/Luca5Eckert/VellumHub.git refs/heads/main
fatal: unable to access 'https://github.com/Luca5Eckert/VellumHub.git/': Could not resolve host: github.com
```
Combined shell command exit 128 (last command). Individual durations/exit codes not captured; do not infer them. Maven and Docker not on PATH; dependency resolution, Docker daemon, local clean checkout and wrapper execution not verified. Connector reads at pinned SHA succeeded; no local Git credentials or production resources used. AGENTS.md and all nine issue-routed skills were read. Reviewed root/service POMs, CI, AFF catalog/evidence generator, relevant source/tests and docs. The distributed-e2e profile adds the cross-service module; it is not by itself a test tag filter. Both affected service POMs target Java 21, use Enforcer at validate and Testcontainers 1.21.4; distributed support is enabled unless productionImageBuild is set.

## Existing CI evidence, not a fresh HE-02 execution

GitHub Actions API returned exact base SHA for the jobs below. Source: [context run](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792006) and [base verification run](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206). Recorded job/step metadata only. Direct log retrieval timed out; per-case XML, assertions and skip counts have not been inspected. The whole publication workflow was still running when inspected; no publication or deployment was initiated by this task.

| Job/step | Observed conclusion | Step duration |
|---|---|---|
| [Agent context job](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792006/job/150898703451) | success | job 5 s |
| [Maven verify / reactor](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704446) | success | 474 s |
| [Recommendation distributed shard](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704441) | success | 135 s |
| [Catalog distributed shard](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704418) | success | 68 s |
| [Distributed evidence aggregate](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150900177616) | success | generator 1 s |

Reactor CI command: `bash tools/ci/retry_dependency_resolution.sh mvn -B -ntp -DexcludedGroups=distributed clean verify`. Recommendation shard command: `bash tools/ci/retry_dependency_resolution.sh mvn -B -ntp -T 2 -Pdistributed-e2e -pl services/recommendation-service -am -Dgroups=distributed -DexcludedGroups=book-avro-e2e,preference-avro-e2e test`. Step durations are timestamp differences, not individual test runtime. These observations are useful baseline references, not proof of each target assertion, a fresh experiment, or a negative-control result. Recover AFF artifacts and original distributed JUnit shard by matching SHA; check required cases before recording PASS. Artifact retention is limited; archive sanitized evidence privately when retrieved.

## Cloud baseline retry

Clean checkout at `892c9563e29ed5dd16b05157de1b749ec86115dc`. Java 21.0.13, Python 3.12.14 and Maven Wrapper 3.9.11. Managed Docker reported 29.9.2. The Maven retry used temporary proxy settings and the system Java trust store. The bundled Java runtime included no Java 21 compiler. A checksum-verified Temurin JDK 21.0.13.1 was installed in a temporary directory for the subsequent Maven runs.

Each check below exited with code 0. Durations are elapsed shell time. The exact commands appear in `baseline-results.json`.

| Gate | Observation | Duration (ms) |
| --- | --- | --- |
| CONTEXT | 14 tests passed; 0 skipped | 129 |
| STATIC | 27 tests passed; 0 skipped | 104 |
| BOUND | AFF-BOUND-003 passed: no service-to-service Maven declarations | 20 |
| DATA | AFF-DATA-004 configuration check passed: database URLs match dedicated instances | 39 |
| DOCS | Architecture validation passed: 24 pages, 6 service codes and 24 unique IDs | 70 |
| AFF-STATIC | AFF-BOUND-003 and AFF-DATA-004 passed with negative fixtures | 163 |

## Cloud Catalog baseline

The focused Maven Wrapper command in baseline-results.json exited 0 in 6 min 24 s. The duration is for the shared invocation. Surefire XML from services/catalog-service/target/surefire-reports reported the following counts.

| Suite | Passed | Failed | Errors | Skipped |
| --- | --- | --- | --- | --- |
| UpdateBookHandlerTest | 6 | 0 | 0 | 0 |
| CatalogArchitectureFitnessTest | 6 | 0 | 0 | 0 |
| GetBookListByIdUseCaseTest | 4 | 0 | 0 | 0 |
| OAuthScopeBoundaryTest | 41 | 0 | 0 | 0 |

## Cloud Recommendation and container checks

The Maven Enforcer invocation exited 0 in 1.956 s. Both Catalog and Recommendation logged a passing BannedDependencies rule under aff-bound-003-transitive-service-isolation.

The Recommendation focused unit suite exited 0 in 4.968 s. Surefire XML for ApplyBookEventUseCaseTest recorded five tests with zero failures, errors or skips. An earlier sandboxed run blocked Mockito self-attachment. The retry used the same process access as the Reactor and ran offline.

The focused distributed invocation exited 1 in 17 min 19 s. Surefire recorded one class-initialization error and zero semantic failures. Docker could not extract confluentinc/cp-kafka:7.5.0 because the daemon ran out of space. Direct pulls for Kafka and pgvector/pgvector:pg15 confirmed the extraction failure. The behavioral report exited 1 with AFF-EVT-006 and AFF-EVT-007 labeled FAIL by the compiler. The baseline classifies both as BLOCKED because the JUnit error occurred during container setup.

## Cloud Reactor baseline

The Maven Reactor exited 1 in 13 min 13 s. Catalog, Engagement and User completed successfully. Recommendation reported 302 tests, zero assertion failures and one initialization error. FlywayPostgresIntegrationTest could not start because Docker ran out of space extracting pgvector/pgvector:pg15. Gateway and Auth were skipped by the Reactor after that error. The Reactor is BLOCKED.

## CI artifact replay

On 2026-12-24, main [ae0528b](https://github.com/Luca5Eckert/VellumHub/commit/ae0528b29a5ec9d1777966f59a81412f32869123) differed from the pinned base only under tools/harness/evaluation. The experiment remains on 892c9563. A clean detached worktree on that revision passed 14 harness and 27 architecture tests with Python 3.12.16. This workspace has OpenJDK 21.0.13.1 and Maven 3.9.11 but no Docker CLI or managed socket.

The [base run](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206) retained four original distributed JUnit archives and both AFF reports. The replay checked each ZIP against its GitHub SHA-256 in [ci-artifacts.json](ci-artifacts.json), checked report provenance and regenerated the behavioral results with the base compiler. The following counts come directly from Surefire XML. No failures, errors or skipped cases appeared in these shards.

| CI job | Artifact ID | Executed | Relevant observation |
|---|---|---:|---|
| [Catalog](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704418) | 16651883211 | 21 | Distributed selection |
| [Engagement](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704460) | 16652465584 | 11 | Distributed selection |
| [Recommendation](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704441) | 16652256275 | 22 | 16 ConsumerIdempotencyDistributedTest cases |
| [Cross-service](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/job/150898704415) | 16651333476 | 1 | CatalogToRecommendationE2ETest |

The required Book methods each occurred once in ConsumerIdempotencyDistributedTest (16 tests, 12.391 s). Surefire reported the following individual durations.

| Case | Seconds | Result |
|---|---:|---|
| failedBookProjectionRollsBackBothCheckpointAndProcessedEvent | 0.037 | PASS |
| bookRedeliveryDoesNotRebuildVectorAndPersistsEventIdentity | 0.013 | PASS |
| bookRevisionGapDoesNotAdvancePostgresCheckpoint | 0.011 | PASS |

The [behavioral report](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/artifacts/16652680070) recorded 55 cases. Regeneration matched all 11 rule outcomes, including PASS for AFF-EVT-006 and AFF-EVT-007. The [reactor report](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206/artifacts/16652077728) counted 844 cases, with two non-applicable skips reported for each structural rule. Original reactor XML was unavailable. No all-pass inference is made from that count.

The original CI step duration covers the whole shard. Numeric exit codes were unavailable. The local replay duration covers artifact processing only. CI uses distributed tags, explicit exclusions and a selected cross-service class. It cannot establish full distributed-e2e verify, control sensitivity or private evaluator independence. The original Cloud BLOCKED rows remain unchanged.
