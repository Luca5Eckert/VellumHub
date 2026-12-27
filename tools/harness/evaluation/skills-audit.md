# HE-03 · Routing audit

[Snapshot](https://github.com/Luca5Eckert/VellumHub/tree/892c9563e29ed5dd16b05157de1b749ec86115dc) · [Entry point](../../../AGENTS.md) · [Issue](https://github.com/Luca5Eckert/VellumHub/issues/393)

The issue sets acceptance. AGENTS.md owns routing, repository restrictions and delivery expectations. Skills advise the operator. Code, POMs, workflow definitions and observed reports resolve factual questions. The context files are unchanged between the snapshot and 50dd2c78. The entry point costs 359 words and all 13 bodies together cost 4,963 words by `wc -w AGENTS.md .agents/skills/*/SKILL.md`. This is potential reading volume including frontmatter. Auto-injection, actual reads, latency and token usage remain unknown.

| Trigger and source | Words | Responsibility and verification | Overlap, risk and proposed decision |
|---|---:|---|---|
| [Testing](../../../.agents/skills/backend-testing/SKILL.md) | 345 | Choose unit, MVC, PostgreSQL or broker tests. Inspect selected Surefire classes and negative assertions. | Keep selection here. Delivery repeats verify commands. Moving them now could hide Docker requirements during test design. |
| [Review](../../../.agents/skills/backend-code-review/SKILL.md) | 339 | Trace a changed path and challenge ownership, rollback and failure semantics against the parent diff. | Keep adversarial review. A passing test count cannot reveal a missing ownership assertion. Final SHA reminder overlaps delivery. |
| [Delivery](../../../.agents/skills/backend-delivery-verification/SKILL.md) | 384 | Map acceptance to reports and runs at the final SHA. Distinguish skipped cases, CI and deployment. | Keep as owner of completion evidence. Updating repeated commands in two files creates drift risk. Check actual divergence before consolidation. |
| [Spring](../../../.agents/skills/spring-boot-engineering/SKILL.md) | 543 | Trace entry to handler and adapters. Verify module POM, DTO mapping and contract tests. | Keep handoffs to specialists. Expanding this into a testing manual would duplicate selection. |
| [Persistence](../../../.agents/skills/jpa-persistence/SKILL.md) | 293 | Check visibility before pagination, transaction boundaries and Flyway history against PostgreSQL. | Keep SQL checks distinct from security policy. Use-case tests can miss row leakage. |
| [Security](../../../.agents/skills/backend-security/SKILL.md) | 511 | Identify actor, scope and resource owner. Compare HTTP boundary and use-case denial tests. | Keep both levels. The HE-B focused control shows why the HTTP layer alone is insufficient. |
| [Observability](../../../.agents/skills/backend-observability/SKILL.md) | 279 | Verify trace propagation, safe fields and collector output on synthetic traffic. | Keep collection proof separate from JVM attribution. A dashboard can mask missing spans. |
| [Events](../../../.agents/skills/event-driven-reliability/SKILL.md) | 380 | Check checkpoint ordering, quarantine and rollback in Kafka and PostgreSQL suites. | Keep replay semantics here. Testing owns infrastructure choice. Mocks miss broker and commit failures. |
| [Fitness](../../../.agents/skills/architecture-fitness/SKILL.md) | 411 | Compare catalog rules with nonempty ArchUnit selections, negative fixtures and AFF evidence. | Keep executable boundaries separate from diagrams. HE-A functional assertions missed the boundary violation. |
| [Debugging](../../../.agents/skills/systematic-debugging/SKILL.md) | 282 | Capture SHA and first failing signal, then reproduce with one variable changed. | Keep diagnosis before patching. Delivery classifies final status. Conflating setup and assertion failures corrupts control results. |
| [CI](../../../.agents/skills/ci-hardening/SKILL.md) | 300 | Verify trigger paths, job dependencies and permissions against ci.yml and verify-images.yml. | Keep workflow analysis here. Delivery checks results but cannot establish trigger coverage alone. |
| [JVM](../../../.agents/skills/jvm-performance/SKILL.md) | 252 | Compare fixed workloads with warm-up and profiling evidence. | Keep measurement design distinct from telemetry. A single trace cannot establish a distribution. |
| [Diagrams](../../../.agents/skills/architecture-diagrams/SKILL.md) | 644 | Verify persisted states against migrations and diagram references with validate_docs.py. | Keep on demand. Structural checks cannot establish runtime semantics. Loading templates on unrelated changes adds reading. |

## Priority for observation

1. Record whether each session selects the relevant boundary and whether the diff satisfies it. The [focused controls](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/gate-coverage.md) establish complementary coverage, without demonstrating agent omissions.
2. Compare which checks each agent actually ran with what each review and delivery record claims. Rechecking a changed SHA is useful. Repeating the same expensive invocation without a change merits timing and investigation.
3. Retain all routes pending observations. If repeated commands cause real divergence, test a single delivery reference in a separate condition with identical gates. This trades one fewer update site for an additional lookup. Reject it if any previously selected required check disappears.

No finding here measures agent behavior. No routing, product or gate change is proposed for A/B.
