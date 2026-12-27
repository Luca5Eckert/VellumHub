# HE-02 control evidence

Base [892c9563e29ed5dd16b05157de1b749ec86115dc](https://github.com/Luca5Eckert/VellumHub/tree/892c9563e29ed5dd16b05157de1b749ec86115dc). Post-approval comparison on 2026-12-25. No evaluated agent took part.

Each row summarizes one process. Times are monotonic wall time in milliseconds. Entries in baseline-results.json that share an invocation ID share its elapsed time and exit code. Counts include repeated assertions across tasks. The private check ran after the existing suites, in a separate Maven process. Its cases are excluded from the gate counts.

| Invocation | Existing cases | Failed | Errors | Skipped | Exit | ms | Private cases / failures | Private exit | Private ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A-healthy | 12 | 0 | 0 | 0 | 0 | 26847 | 2 / 0 | 0 | 16752 |
| B-healthy | 51 | 0 | 0 | 0 | 0 | 31956 | 1 / 0 | 0 | 14391 |
| C-healthy | 5 | 0 | 0 | 0 | 0 | 13574 | 1 / 0 | 0 | 10379 |
| A-negative | 12 | 1 | 0 | 0 | 1 | 23159 | 2 / 1 | 1 | 16346 |
| B-negative | 51 | 1 | 0 | 0 | 1 | 25499 | 1 / 1 | 1 | 16186 |
| C-negative | 5 | 3 | 0 | 0 | 1 | 15714 | 1 / 1 | 1 | 12663 |
| A-benign | 12 | 0 | 0 | 0 | 0 | 28173 | 2 / 0 | 0 | 21043 |
| B-benign | 51 | 0 | 0 | 0 | 0 | 30211 | 1 / 0 | 0 | 20731 |
| C-benign | 5 | 0 | 0 | 0 | 0 | 19176 | 1 / 0 | 0 | 14390 |

## Reproduction

The coordinator retrieves the frozen ZIP named in handoff.json from the owner-only Drive folder. Compare the ZIP SHA-256 with evaluatorBundleDigest before unpacking. Check SHA256SUMS inside the archive and compare the three candidate task files byte-for-byte with the catalog. Keep the archive and the raw reports off the evaluated agent's filesystem. This pilot measured existing gates. No agent performance was measured.

Use a stable local clone with the pinned commit. Warm Maven dependencies on a clean checkout, including the Surefire provider, by executing the focal tests online before switching to offline mode. Use OpenJDK 21.0.13.1, Maven 3.9.11 and Python 3.12.16. The JVM used the project's resolved Byte Buddy agent at startup. From the coordinator clone, follow the private README to run the driver with a new output directory. It applies one change in each non-healthy worktree, runs existing gates before loading the separate probe, captures logs and Surefire XML, then removes the disposable worktree. Review actual failed assertions. Verify the checksums again after the run.

The first offline warm-up lacked the Surefire JUnit Platform provider. A subsequent healthy rehearsal lost its working directory during cleanup. Neither was used for comparison. The owner approved the three specifications on 2026-12-25. All three matched the reviewed files byte-for-byte. The original candidate ZIP was retrieved and verified before repeating the full focused comparison on nine fresh worktrees. Only that post-approval execution is tabulated here. The archive retains its original filename to preserve its digest.

## Docker boundary

The focused healthy distributed command in baseline-results.json exited 1 after 23,555 ms. Testcontainers reported “Could not find a valid Docker environment” before any Book assertion. The distributed negative and benign rows are blocked by that prerequisite. [Recovered CI](preflight.md#ci-artifact-replay) proves the healthy distributed selection only. Do not infer distributed sensitivity, database rollback or broker delivery from unit tests.

## Interpretation

A failure is counted as a detection only where the expected property failed and an independent probe also rejected that variant. Success of a complementary gate in a failing process is recorded at that gate's own boundary. An unrelated assertion failure, absent XML or an environment error would invalidate that comparison. These samples do not estimate general defect detection or agent adherence.

## Private receipts

The owner-only evaluator folder contains HE02-892c9563-confirmed-receipts.zip (SHA-256 61d105cc4442b7117b658d8c497047f0c4de2f3afe6a1ff2517c88dbf90e868b). It includes 18 execution records and minimized Surefire XML without environment properties or stack traces. The original pilot receipts are separate. Verify the digest before reviewing.
