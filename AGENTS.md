# VellumHub — agent entry point

## Source of truth and scope
Read the issue/PR, repository code and tests, relevant ADR, and existing .github/workflows before editing. GitHub issues are the executable backlog; Obsidian Vault provides explanatory knowledge and is not code or CI proof. Use a feature branch for changes; do not merge, deploy or publish without request.

## Agent skills (load only what the task needs)
- Java/Spring feature: .agents/skills/spring-boot-engineering/SKILL.md
- JPA/SQL/Flyway: .agents/skills/jpa-persistence/SKILL.md
- Java unit/integration/contract tests: .agents/skills/backend-testing/SKILL.md
- OAuth2/JWT/permissions: .agents/skills/backend-security/SKILL.md
- OpenTelemetry/latency: .agents/skills/backend-observability/SKILL.md
- Architecture boundaries: .agents/skills/architecture-fitness/SKILL.md
- Kafka/outbox/schema/evolution: .agents/skills/event-driven-reliability/SKILL.md
- Fault investigation: .agents/skills/systematic-debugging/SKILL.md
- PR self-review: .agents/skills/backend-code-review/SKILL.md
- CI/pipeline security: .agents/skills/ci-hardening/SKILL.md
- JVM performance: .agents/skills/jvm-performance/SKILL.md
- Before delivery: .agents/skills/backend-delivery-verification/SKILL.md
- Architecture docs (C4, sequence, state diagrams): .agents/skills/architecture-diagrams/SKILL.md

Keep active routes as top-level `- Topic: .agents/skills/<name>/SKILL.md` entries in this section. Skill frontmatter uses exactly `name` (matching its directory) and `description` (a single-line plain-text string starting with a letter; no YAML comments or special scalar syntax). Verify context changes with `python -m unittest discover -s tools/harness -p 'test_*.py' -v`. This checks structural integrity, not agent routing decisions or instruction adherence.

Each skill has one owner topic; do not add overlapping supplements. Maintain skills with the skill-creator workflow: specific, trigger-rich descriptions, explained reasons instead of bare rules, and no overlapping skills.

## Validation and quality
Preserve existing Maven profiles, architecture fitness rules and CI gates. Use focused tests during implementation, then the appropriate reactor validation (mvn -B verify); when distributed behavior changes, include relevant Docker-backed / -Pdistributed-e2e checks if the environment supports them. Consult docs/ARCHITECTURE_FITNESS_FUNCTIONS.md and tools/architecture/ for architecture tests. Documentation describes the current code as diagrams under docs/architecture; history belongs in the Vault, so remove superseded pages instead of annotating them. Report skipped/not-run tests rather than claiming green. Confirm CI and acceptance against the exact PR SHA. A green single job, a merged PR and a deployment are distinct evidence stages.

## Project discipline
Use small, coherent commits with behavior and its tests together where appropriate. Avoid unrelated edits. No secrets, credentials, internal employer material or production data in this public repository. A skill does not override an explicit repo rule, issue acceptance, security policy or measured evidence.
