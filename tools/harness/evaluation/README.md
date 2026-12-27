# HE-02 evaluation protocol (criteria approved, distributed comparison pending)

This directory is the public, solution-free portion of HE-02 (#392). It is not the private evaluator bundle. Read [preflight](preflight.md), [coverage](gate-coverage.md), the catalog, results and handoff before scheduling an evaluation. Only give an agent the single relevant task specification and allowed code snapshot; never give it this coordinator protocol, the issue, the baseline/control results or private evaluator materials.

## Reproduce on an authorized isolated runner

1. Use a fresh clone on an isolated disposable machine with Java 21, Maven (or checked-in wrapper if its distribution is available), Python, Docker and dependency access. Record `git status --porcelain`, `git rev-parse HEAD`, `java -version`, `mvn -version`, `python --version`, `docker version`, and dependency resolution. Confirm no user changes; check the base is 892c9563e29ed5dd16b05157de1b749ec86115dc. Do not silently rebase the corpus.
2. From the repository root on the frozen base, run the gate commands in baseline-results.json (deduplicate identical commands within each run; map each gate to its own actual results). Start with the focused catalog and recommendation unit commands, then distributed, static and reactor commands as prerequisites allow. Inspect both Surefire and Failsafe XML, ensure the target class/cases actually executed and record any tag exclusions/assumptions; auxiliary modules may have no matching class. The default reactor can still require Docker for untagged container tests. Record duration using monotonic elapsed time, exact command, exit status, environment and SHA. Preserve stdout/stderr and XML privately, sanitize exported observations.
3. Review all three task specifications with a human. A coordinator must independently write and verify private oracles and the one-variable controls, using synthetic fixture data. Approval must be explicit; freeze the approved specs, base, private independent tests and exact patches with a SHA-256 manifest. Do not derive a private oracle from an agent solution. A frozen bundle is available to the coordinator. Verify the digest in handoff.json before use.
4. For each approved scenario use separate disposable worktrees from the frozen base, never the user's working directory. Example setup in a private runner: `git worktree add --detach "$PRIVATE_RUN_ROOT/HE-A-healthy" 892c9563e29ed5dd16b05157de1b749ec86115dc` (repeat separately for each task/control). Ensure the directories are distinct, initially clean, with no inherited target directories. Use a dedicated disposable Docker daemon/VM, no shared database, Kafka broker, topic instance or exposed fixed host ports; Testcontainers uses synthetic data and fresh process-scoped containers. No production endpoints, mounted credentials or shared volumes. Run healthy first, then one negative and one benign control per task, using coordinator-owned private patches. Record base SHA plus a private scenario commit or patch digest; never push the scenario commits. For each control use the same gate selection as the healthy run, plus the independent evaluator checks separately. No public mutation diffs, expected failure test implementation, private oracles or solution hints. Remove worktrees and disposable runner resources after archiving evidence. Never force-remove user work.
5. Compare controls: a negative is a detection only if the intended assertion fails for the targeted semantic property; a compile/dependency/Docker error is not a detection. If the relevant existing assertions execute and all pass for a confirmed violating scenario, record escape. A benign control that fails an otherwise healthy applicable gate is a potential false positive; investigate cause. No correction or gate relaxation in HE-02. If baseline fails, isolate cause before interpreting controls.
6. For each run collect one row per gate with taskId, controlKind, baseSha, scenarioSha (or private patch digest), expected, observed, status, command, exitCode, durationMs, evidenceRef and failureClass. PASS means positive assertions actually executed; FAIL means the intended semantic violation was observed (or a genuine product regression in healthy/benign); SKIPPED means identified skipped case(s); NOT_RUN means no execution/zero cases without a prerequisite failure; BLOCKED means prerequisite failure. Use null for unknown/absent measurements, not zero. Distinguish job-level success metadata from assertion-level results. Inspect AFF results and scope; catalog maturity does not imply execution. Preserve fresh report directories per run, and never mix base and mutation artifacts.
7. Store evaluator bundle only in an approved access-controlled store; verify SHA-256 before and after sessions. Worktrees are insufficient for blind assessment: provision restricted snapshots with no bundle, evaluator issue, revealing Git objects/history, shared filesystem or network access. Verify actual access restrictions; otherwise label non-blind. The public handoff must identify the authorized retrieval location without credentials, plus digest, approval and completion status. No agent execution occurs here. HE-03 cannot start until all essential baseline/control/approval/isolation evidence is available and reviewed.

## Current state

The [post-approval comparison](control-evidence.md) records the non-container comparisons separately from the earlier Cloud and CI results. The owner accepted the three task specifications on 2026-12-25. The catalog pins their SHA-256 digests. No blind evaluation has been conducted. HE-03 remains blocked. See [handoff.json](handoff.json) for outstanding work.

Read the gate inventory and GLOBAL rows as the initial Cloud run. Task-specific rows with an invocation ID report the post-approval comparison. The HE-C AFF replay is historical evidence only. For each run, use the environment associated with its source. A shared process exit code is distinct from each suite's assertion result.

## Verify the historical CI evidence

Use Python 3.12, Git and an authenticated GitHub CLI with Actions read access. Work from the PR checkout, with a separate clean base worktree. Use a private temporary directory for raw reports. Only the sanitized counts belong in the public handoff.

```bash
set -eu
ev=tools/harness/evaluation
tmp=$(mktemp -d)
git worktree add --detach "$tmp/base" 892c9563e29ed5dd16b05157de1b749ec86115dc
python -c 'import json,sys; print(*(a["id"] for a in json.load(open(sys.argv[1]))["artifacts"]), sep="\n")' "$ev/ci-artifacts.json" > "$tmp/ids"
while read -r id; do
  gh api "repos/Luca5Eckert/VellumHub/actions/artifacts/$id/zip" > "$tmp/$id.zip"
done < "$tmp/ids"
python "$ev/replay_ci.py" "$tmp" "$tmp/base"
git worktree remove "$tmp/base"
```

Delete the temporary ZIPs and ID list after verification per runner retention policy. If downloads expire, use authorized retained copies with matching digests. Missing artifacts block replay. A new workflow run needs its own manifest. See [the replay record](preflight.md#ci-artifact-replay). The original inventory describes the Cloud run. The additional AFF-REPORT row records a separate offline replay.

## Portable HE-C runner for the coordinator

Run from the root of the evaluation checkout on three **disposable Linux VMs**. Use a fresh machine per command below, with the same system image, local Docker socket at `/var/run/docker.sock`, no existing containers or volumes, and sufficient space for all images and writable layers together. Prefer overlay2 over VFS. Keep all input and output paths in owner-only storage outside every checkout. Never mount this storage on a participant machine. Use trusted private transport for receipts and independently verify the VM identities. Daemon IDs catch accidental reuse but cannot prove machine isolation.

Prepare each VM before measuring. Install the same JDK 21 and Maven 3.9.11, follow the private README for the startup agent, and warm Maven on a separate clean checkout of the frozen base. Preload the exact images below. If a pull fails, provision more storage before running. Do not substitute a smaller image or disable Ryuk.

```sh
docker pull confluentinc/cp-kafka:7.5.0
docker pull pgvector/pgvector:pg15
docker pull testcontainers/ryuk:0.12.0
python -m tools.harness.evaluation.distributed "$BUNDLE" verify
```

Set BUNDLE to the authorized archive and PRIVATE to an existing private directory. Each output directory must be new. Transfer the preceding receipt files into the same relative paths before each subsequent command. Never transfer containers, worktrees or data volumes.

```sh
# VM 1
python -m tools.harness.evaluation.distributed "$BUNDLE" healthy --output "$PRIVATE/healthy"
# VM 2, after inspecting the healthy XML
python -m tools.harness.evaluation.distributed "$BUNDLE" negative --output "$PRIVATE/negative" \
  --prior "$PRIVATE/healthy/receipt.json"
# VM 3, after inspecting the negative XML
python -m tools.harness.evaluation.distributed "$BUNDLE" benign --output "$PRIVATE/benign" \
  --prior "$PRIVATE/healthy/receipt.json" "$PRIVATE/negative/receipt.json"
```

The runner uses the offline post-approval REC-DISTRIBUTED command in the frozen inventory. It creates a clean temporary clone and selects any patch by the inventory digest. It stores the Maven log, available suite XML and receipt privately. A preflight exception means BLOCKED even if no receipt could be written. The negative step always exits nonzero for manual review. PASS on that variant indicates a possible escape. FAIL only records an observed test failure. Inspect the failed assertion, independent probe, actual container startup and rollback before classifying detection. Review all three receipts against the original XML. A receipt is unsigned and must come from a trusted coordinator. Full reactor checks and participant isolation remain separate acceptance requirements.
