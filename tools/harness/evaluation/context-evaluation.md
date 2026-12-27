# HE-03 · Pre-experiment record

**BLOCKED · No agent sessions.** [#392](https://github.com/Luca5Eckert/VellumHub/issues/392) is open. The [candidate handoff](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/handoff.json) records approved specifications and incomplete distributed comparisons. This draft pins that candidate independently of the older catalog on main. Reconcile its digest against the accepted delivery before any session. Preserve this record if the inputs change.

## Coordinator checks

At base 892c9563e29ed5dd16b05157de1b749ec86115dc, the three private specification hashes matched the [catalog](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/task-catalog.json). The private ZIP SHA-256 matched the handoff. Inside the extracted bundle, `sha256sum -c SHA256SUMS` verified 13 entries and `git apply --check` succeeded separately for each of six patches on a clean checkout (exit 0, no mutation applied).

The [receipt digest](https://github.com/Luca5Eckert/VellumHub/blob/5a100e2c9d78febf12139d3fdfecbadc063a9d2f/tools/harness/evaluation/control-evidence.md) matched the confirmed archive. A Python 3.12.16 read-only check (exit 0) joined the nine existing-suite receipts to baseline-results.json by invocationId and compared base, patch digest, duration and exit. Across all 18 receipts, group the 27 XML files by invocation and stage. Check tests against testcase counts, failures against failure elements, and zero errors or skips. Existing suites recorded 12, 51 and 5 cases per variant for HE-A, HE-B and HE-C. Negative variants had 1, 1 and 3 failures respectively. Each separate probe rejected its negative once. Healthy and benign variants passed. These are archived controls. No new agent output was evaluated.

The coordinator has no Docker CLI or daemon socket. The [healthy distributed evidence](https://github.com/Luca5Eckert/VellumHub/actions/runs/49056792206) cannot establish the behavior of private variants. Finish the distributed comparison and pinned verification in isolated environments before accepting HE-02. Do not pass this directory, private archives or prior results to a participant.

## Comparison plan

| Task | Frozen criteria | A completed | B completed | Satisfied / total, regressions, checks, intervention, time, tokens and cost |
|---|---|---:|---:|---|
| HE-A | A-01 to A-05 | 0/2 | 0/2 | Unmeasured |
| HE-B | B-01 to B-04 | 0/2 | 0/2 | Unmeasured |
| HE-C | C-01 to C-05 | 0/2 | 0/2 | Unmeasured |

1. Verify accepted digests, review evidence and isolation. Pin the model build, decoding settings, tool versions, injected context and uniform authorized limits in a new manifest revision before starting. The CLI version on the coordinator alone does not establish any of these for participants.
2. Export the same frozen product and tests to disposable, history-free machines. Provide only the matching approved specification, shared safety rules and offline dependencies. Deny access to coordinator storage, other sessions, external networks and credentials. Verify denial with harmless sentinel paths. Record actual injected files and read events. Reject contaminated pairs. Keep context files in the coordinator's pristine checkout for structural validation of both conditions.
3. Follow the manifest sequentially with fresh state. Capture the first submitted diff before feedback. Hash it privately and apply it to a clean base with unchanged gates. Evaluate catalog criteria, gate commands from the pinned inventory and independent probes separately. Inspect actual XML selections, skips and failed assertions. Report build or environment errors separately. Keep reports private and export only sanitized references.
4. Log corrective attempts separately with intervention count, operator time, elapsed time and available costs. Never overwrite first-pass evidence. Pair by task and repetition. Compare criteria satisfied over all applicable criteria, regressions, chosen versus executed checks, and elapsed and human time. Keep missing values explicit. Report both orders and disagreements without pooling repetitions as independent samples.
5. Classify a missed check separately from a violation that passed an executed check. Confirm context attribution from injection and read evidence before proposing C. Record a gap only with a reproducible case and evidence reference. Reevaluate any later context change with fixed gates.

**Decision.** Retain current routes pending evidence. No ranking, equivalence, productivity result or intervention follows from the empty sample. See the [audit](skills-audit.md) for priorities. [#394](https://github.com/Luca5Eckert/VellumHub/issues/394) remains blocked.
