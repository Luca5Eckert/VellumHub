# HE-04 · Pilot 02 intake, 2026-12-26

**BLOCKED** · [#394](https://github.com/Luca5Eckert/VellumHub/issues/394) requires accepted [#392](https://github.com/Luca5Eckert/VellumHub/issues/392) and [#393](https://github.com/Luca5Eckert/VellumHub/issues/393). Both remain open. Keep the decision provisional. An incomplete experiment cannot support a final NO-CHANGE.

## Evidence reviewed

[Main](https://github.com/Luca5Eckert/VellumHub/tree/50dd2c78dac8bf35cb5d04b91cb6caa29a45d727/tools/harness/evaluation) predates the approval recorded in [#397](https://github.com/Luca5Eckert/VellumHub/pull/397). The [candidate handoff](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/handoff.json) still sets nextPhaseReady to false. Catalog, results and handoff agree on base 892c9563e29ed5dd16b05157de1b749ec86115dc. All three specification SHA-256 values match the approved catalog. For each task, `git diff --exit-code 892c9563 50dd2c78 -- <catalog scope paths>` returned 0. This comparison excludes dependency and runtime drift.

[Original measurements](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/control-evidence.md) · [Commands and observations](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/baseline-results.json)

| Requirement | Negative detection | Benign | Negative / benign wall time |
|---|---|---|---|
| HE-A update dependency boundary | CAT-ARCH rejected 1/1 | accepted | 23159 / 28173 ms |
| HE-B forbidden list read | LIST-UNIT rejected 1/1 | accepted | 25499 / 30211 ms |
| HE-C checkpoint revision | REC-UNIT rejected 1/1 | accepted | 15714 / 19176 ms |
| HE-C database and broker | BLOCKED | BLOCKED | unavailable |

Each timing covers one focused Maven process, excluding the independent probe. FAIL in the historical negative rows means the gate rejected the defect. Zero escapes and zero false positives across three focused pairs. Functional update tests alone missed the architecture violation and HTTP scope tests alone missed ownership. Their complementary checks caught both. Duplicating them adds maintenance without demonstrated benefit. No evidence establishes that an agent omitted either check.

## Acceptance and next execution

| Criterion | Evidence and disposition |
|---|---|
| Prioritized finding and mechanism | BLOCKED. No HE-03 results or regression register on main or the candidate. No gap selected. |
| Negative and benign replay | NOT_RUN. Historical observations above are separate from new pairs. |
| Preserve existing checks | Only evaluation records changed. No selector, context, services or workflow edits. |
| Structural and reactor verification | See exact-head PR checks. Local OpenJDK 21.0.13.1, Python 3.12.16. On reviewed main, `./mvnw -B -DexcludedGroups=distributed clean verify` exited 1 fetching Maven 3.9.11 before build. No Docker socket or CLI. Local distributed verify NOT_RUN. |
| Cost and rollback | No new CI steps. No paired timing, rework or cost delta. No runtime rollback required. |
| Isolation and publication | Public summaries only. No private controls, production data, deployment or external publication. |
| Agent adherence and operations | Unmeasured. Context integrity checks cannot establish routing, agent efficiency or production reliability. |

Complete the pinned reactor and distributed runs plus isolated HE-C controls for #392. The candidate's successful validation run covers its own healthy code only. After acceptance, verify the frozen evaluator privately and complete #393 with isolated sessions. Check the six inputs listed in handoff-he04.json against the accepted SHA. For each reported escape reproduce on its original SHA and current main before choosing up to two changes. Retain both controls and roll back any intervention that rejects the benign case or masks a failure. If complete evidence shows no actionable gap, record NO-CHANGE. No independent defect is established yet.
