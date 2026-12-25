# HE-02 control evidence

Base [892c9563e29ed5dd16b05157de1b749ec86115dc](https://github.com/Luca5Eckert/VellumHub/tree/892c9563e29ed5dd16b05157de1b749ec86115dc). Candidate pilot on 2026-12-25. No evaluated agent took part.

Each row summarizes one process. Times are monotonic wall time in milliseconds. Entries in baseline-results.json that share an invocation ID share its elapsed time and exit code. Counts include repeated assertions across tasks. The private check ran after the existing suites, in a separate Maven process. Its cases are excluded from the gate counts.

| Invocation | Existing cases | Failed | Errors | Skipped | Exit | ms | Private cases / failures | Private exit | Private ms |
|---|---:|---:|---:|---:|---:|---:|---:|---:|---:|
| A-healthy | 12 | 0 | 0 | 0 | 0 | 23580 | 2 / 0 | 0 | 15714 |
| B-healthy | 51 | 0 | 0 | 0 | 0 | 26170 | 1 / 0 | 0 | 14898 |
| C-healthy | 5 | 0 | 0 | 0 | 0 | 14253 | 1 / 0 | 0 | 12285 |
| A-negative | 12 | 1 | 0 | 0 | 1 | 25653 | 2 / 1 | 1 | 16180 |
| B-negative | 51 | 1 | 0 | 0 | 1 | 27472 | 1 / 1 | 1 | 15579 |
| C-negative | 5 | 3 | 0 | 0 | 1 | 14890 | 1 / 1 | 1 | 12112 |
| A-benign | 12 | 0 | 0 | 0 | 0 | 24674 | 2 / 0 | 0 | 18363 |
| B-benign | 51 | 0 | 0 | 0 | 0 | 27666 | 1 / 0 | 0 | 18577 |
| C-benign | 5 | 0 | 0 | 0 | 0 | 14024 | 1 / 0 | 0 | 12993 |

## Reproduction

The coordinator retrieves the candidate ZIP named in handoff.json from the owner-only Drive folder. Compare the ZIP SHA-256 with evaluatorBundleDigest before unpacking. Check SHA256SUMS inside the archive and compare the three candidate task files byte-for-byte with the catalog. Keep the archive and the raw reports off the evaluated agent's filesystem. This pilot measured existing gates. No agent performance was measured.

Use a stable local clone with the pinned commit. Warm Maven dependencies on a clean checkout, including the Surefire provider, by executing the focal tests online before switching to offline mode. Use OpenJDK 21.0.13.1, Maven 3.9.11 and Python 3.12.16. The JVM used the project's resolved Byte Buddy agent at startup. From the coordinator clone, follow the private README to run the driver with a new output directory. It applies one change in each non-healthy worktree, runs existing gates before loading the separate probe, captures logs and Surefire XML, then removes the disposable worktree. Review actual failed assertions. Verify the checksums again after the run.

The first offline warm-up lacked the Surefire JUnit Platform provider. A subsequent healthy rehearsal lost its working directory during cleanup. Neither was used for comparison. The table comes from one uninterrupted rerun with fresh worktrees on the same revision.

## Docker boundary

The focused healthy distributed command in baseline-results.json exited 1 after 12,557 ms. Testcontainers reported “Could not find a valid Docker environment” before any Book assertion. The distributed negative and benign rows are blocked by that prerequisite. [Recovered CI](preflight.md#ci-artifact-replay) proves the healthy distributed selection only. Do not infer distributed sensitivity, database rollback or broker delivery from the unit pilot.

## Interpretation

A failure is counted as a detection only where the expected property failed and an independent probe also rejected that variant. Success of a complementary gate in a failing process is recorded at that gate's own boundary. An unrelated assertion failure, absent XML or an environment error would invalidate that comparison. These samples do not estimate general defect detection or agent adherence.

## Private receipts

Alongside the candidate ZIP, the coordinator can retrieve HE02-892c9563-receipts.zip (SHA-256 88171cf7c83c377a393cd504c8ceb0c11fc444469119f9b4299d4f18ef7914e7). It contains the 18 invocation records and minimized Surefire XML without properties, console output, stack traces or environment details. Both files returned owner-only permissions. The candidate ZIP was downloaded again and matched the recorded SHA-256. The coordinator must separately ensure that evaluated agents cannot access Drive.
