# HE-02 preflight — 2026-12-12 BRT

Base: [892c9563e29ed5dd16b05157de1b749ec86115dc](https://github.com/Luca5Eckert/VellumHub/tree/892c9563e29ed5dd16b05157de1b749ec86115dc). GitHub branches/main API returned this exact head and tree 542fadc4b11904babdf6ad4d1ec552d911f02a0e; matches issue #392. The remote feature branch was created from this SHA. No user working tree was touched. No local checkout or disposable worktree could be created.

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
