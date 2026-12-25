"""Replay the pinned HE-02 evidence offline. Never run Maven or publish raw XML."""
import hashlib
import io
import json
from pathlib import Path
import subprocess
import sys
import tarfile
import tempfile
import zipfile
from xml.etree import ElementTree

HERE = Path(__file__).resolve().parent
SUITE = "com.vellumhub.recommendation_service.share.kafka.ConsumerIdempotencyDistributedTest"
REQUIRED = {
    "bookRedeliveryDoesNotRebuildVectorAndPersistsEventIdentity",
    "bookRevisionGapDoesNotAdvancePostgresCheckpoint",
    "failedBookProjectionRollsBackBothCheckpointAndProcessedEvent",
}


def verified_bytes(path, digest):
    data = path.read_bytes()
    if "sha256:" + hashlib.sha256(data).hexdigest() != digest:
        raise ValueError(f"Artifact digest mismatch: {path.name}")
    return data


def read_shard(stream, root):
    cases = []
    with tarfile.open(fileobj=stream, mode="r:") as archive:
        for member in archive:
            path = Path(member.name)
            if (not member.isfile() or path.is_absolute() or ".." in path.parts
                    or not path.match("*/target/surefire-reports/TEST-*.xml")):
                raise ValueError("Unexpected archive entry")
            dest = root / path
            dest.parent.mkdir(parents=True, exist_ok=True)
            with dest.open("xb") as output:
                output.write(archive.extractfile(member).read())
            suite = ElementTree.parse(dest).getroot()
            tests = suite.findall("testcase")
            if any(int(suite.get(key, "0")) for key in ("failures", "errors", "skipped")):
                raise ValueError("Unexpected suite totals")
            if not tests or len(tests) != int(suite.attrib["tests"]):
                raise ValueError("Incomplete suite")
            for test in tests:
                if any(test.find(tag) is not None for tag in ("failure", "error", "skipped")):
                    raise ValueError("Expected a healthy shard without skips")
                cases.append((test.attrib["classname"], test.attrib["name"]))
    if not cases:
        raise ValueError("Empty shard")
    return cases


def check_book(cases):
    names = [name for suite, name in cases if suite == SUITE]
    if any(names.count(name) != 1 for name in REQUIRED):
        raise ValueError("Missing or duplicated Book evidence")
    return len(names)


def replay(directory, base, root):
    manifest = json.loads((HERE / "ci-artifacts.json").read_text())
    sha, run = manifest["baseSha"], str(manifest["runId"])
    if sha != json.loads((HERE / "task-catalog.json").read_text())["baseSha"]:
        raise ValueError("Manifest and corpus disagree")
    if subprocess.check_output(["git", "rev-parse", "HEAD"], cwd=base, text=True).strip() != sha:
        raise ValueError("Wrong checkout")
    if subprocess.check_output(["git", "status", "--porcelain"], cwd=base):
        raise ValueError("Dirty checkout")
    counts, reports = {}, {}
    for item in manifest["artifacts"]:
        name = item["name"].removesuffix("-" + sha)
        data = verified_bytes(directory / f"{item['id']}.zip", item["digest"])
        with zipfile.ZipFile(io.BytesIO(data)) as archive:
            if name.startswith("distributed-junit-"):
                shard = name.removeprefix("distributed-junit-")
                cases = read_shard(io.BytesIO(archive.read(f"distributed-{shard}.tar")), root)
                counts[shard] = len(cases)
                if shard == "recommendation":
                    print("ConsumerIdempotencyDistributedTest", check_book(cases))
            else:
                report = json.loads(archive.read("fitness-evidence.json"))
                profile = name.removeprefix("aff-")
                if (report["commitSha"], report["workflowRunId"], report["profile"]) != (sha, run, profile):
                    raise ValueError("AFF provenance mismatch")
                reports[profile] = report
    if set(counts) != {"recommendation", "cross-service", "catalog", "engagement"}:
        raise ValueError("Incomplete shard set")
    print("Distributed cases", counts)
    print("Reactor AFF cases", reports["reactor"]["observedJUnitCases"])
    output = root / "evidence"
    subprocess.run([sys.executable, "tools/architecture/generate_evidence.py",
                    "--repo-root", str(root), "--output", str(output), "--sha", sha,
                    "--run-id", run, "--profile", "behavioral",
                    "--require", "AFF-EVT-006", "--require", "AFF-EVT-007"], cwd=base, check=True)
    actual = json.loads((output / "fitness-evidence.json").read_text())
    expected = reports["behavioral"]
    if any(r["observedJUnitCases"] != sum(counts.values()) for r in (actual, expected)):
        raise ValueError("JUnit count mismatch")
    if {r["id"]: r["result"] for r in actual["rules"]} != {
            r["id"]: r["result"] for r in expected["rules"]}:
        raise ValueError("AFF results differ from CI")


if __name__ == "__main__":
    with tempfile.TemporaryDirectory() as tmp:
        replay(Path(sys.argv[1]), Path(sys.argv[2]).resolve(), Path(tmp))
