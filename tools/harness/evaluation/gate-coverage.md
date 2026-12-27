# Gate coverage and limits

Base: 892c9563e29ed5dd16b05157de1b749ec86115dc. This is an inventory of observed source contracts, **not measured detection rates**. The healthy runs are recorded in baseline-results.json. Historical job metadata is in preflight.md. See the [post-approval comparison](control-evidence.md) for the measured sample.

| Gate | Applicable property | Boundary/limitation |
|---|---|---|
| CONTEXT | Structural AGENTS/skills integrity | Does not test agent adherence or task correctness. |
| STATIC / BOUND / DATA | Repository rules, static service/database boundaries and negative fixtures | Not runtime ACLs or deployment isolation. |
| ENFORCER (AFF-BOUND-003) | Transitive deployable dependency isolation at validate | Not package layering or ownership. |
| CAT-UNIT | Catalog partial updates, invalid genre, duplicate, missing book, snapshot change | Mockito and real domain/event factory; no DB commit proof. |
| CAT-ARCH (AFF-STR-001/002) | Handler boundary, domain layering, module cycles and negative fixtures | Package/layout assumptions; not authorization or runtime behavior. |
| LIST-UNIT | Owner/private, intruder/private, public, missing resource | In-process use case; no end-to-end token mapping or lazy-loading proof. |
| HTTP-SCOPE | HTTP human role and scope boundary | Does not independently prove resource ownership. |
| REC-UNIT | Canonical Book outcome, duplicate, gap, cover-only and deletion | Mocks, not PostgreSQL atomicity or broker delivery. |
| REC-DISTRIBUTED (AFF-EVT-006/007) | Canonical duplicate, gap, rollback, concurrency and identity using PostgreSQL/Kafka | Tagged suite; no universal exactly-once/legacy-stream claim. |
| REACTOR | Full non-distributed-tag reactor verification | Untagged tests may still need Docker; excluded tag cannot prove distributed paths. |
| DISTRIBUTED | Opt-in cross-service reactor and tests | Verify profile and effective test selection. |
| DOCS / AFF-STATIC / AFF-REPORT | Documentation and evidence traceability | Compiler reports observed inputs, does not execute behavioral assertions by itself. |

Exact commands, prerequisites, skip interpretation and run slots are in baseline-results.json. Code anchors at pinned base: UpdateBookHandlerTest; CatalogArchitectureFitnessTest; GetBookListByIdUseCaseTest; OAuthScopeBoundaryTest; ApplyBookEventUseCaseTest; ConsumerIdempotencyDistributedTest. Existing docs: docs/ARCHITECTURE_FITNESS_FUNCTIONS.md, docs/SECURITY_SCOPES_RBAC.md, docs/CONSUMER_IDEMPOTENCY.md, docs/DISTRIBUTED_TESTING.md. These public gates are not the private evaluator oracle. Potential limits above are not observed escapes.

## Recovered healthy evidence

[CI artifact replay](preflight.md#ci-artifact-replay) verifies the HE-C distributed anchor on the base and reproduces the two required behavioral AFF outcomes. It supplies positive coverage for redelivery, gaps and rollback. Full reactor and full distributed verification remain separate. Distributed controls still require an isolated Docker runner.

## Post-approval comparison

| Scenario | Rejecting gate | Failed assertions in existing suites | What the other checks established |
|---|---|---:|---|
| HE-A | CAT-ARCH | 1 | The six functional update cases passed. They did not enforce the dependency boundary. |
| HE-B | LIST-UNIT | 1 | All 41 HTTP scope tests passed even though the use case allowed a forbidden read. Keep ownership coverage separate. |
| HE-C | REC-UNIT | 3 | The unit suite compared the supplied checkpoint revision on baseline, cover-only update and deletion. Database state was outside this check. |

All three defective variants were detected by their intended gates. None escaped the combined focused selection. Three benign variants passed without false positives. Separate private checks agreed on every observed comparison. The sample contains one violation per scenario. These results say nothing about other possible defects or the sensitivity of the blocked distributed suite.
