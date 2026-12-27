"""Coordinator only. Run one frozen HE-C selection on a disposable local Docker host."""
import argparse
import hashlib
import io
import json
import os
from pathlib import Path
import shlex
import subprocess
import sys
import tempfile
import time
from xml.etree import ElementTree
import zipfile

from .replay_ci import HERE, REQUIRED, SUITE, verified_bytes

ROOT = HERE.parents[2]
PLAN = json.loads((HERE / "baseline-results.json").read_text())
BASE = PLAN["baseSha"]
ROWS = {r["controlKind"]: r for r in PLAN["runs"]
        if r["taskId"] == "HE-C" and r["gateId"] == "REC-DISTRIBUTED"}
ORDER = ("healthy", "negative", "benign")


def digest(data):
    return hashlib.sha256(data).hexdigest()


def verify_bundle(path):
    handoff = json.loads((HERE / "handoff.json").read_text())
    data = verified_bytes(path, handoff["evaluatorBundleDigest"])
    catalog = json.loads((HERE / "task-catalog.json").read_text())
    if handoff["baseSha"] != BASE or catalog["baseSha"] != BASE:
        raise ValueError("Inconsistent frozen base")
    files = {}
    with zipfile.ZipFile(io.BytesIO(data)) as archive:
        for line in archive.read("SHA256SUMS").decode().splitlines():
            expected, name = line.split(maxsplit=1)
            content = archive.read(name)
            if digest(content) != expected or name in files:
                raise ValueError("Invalid internal checksum")
            files[name] = content
    if len(files) != 13:
        raise ValueError("Incomplete manifest")
    for task in catalog["tasks"]:
        expected = task["specificationSha256"]
        spec = ROOT / task["specificationPath"]
        if digest(spec.read_bytes()) != expected or digest(files[spec.name]) != expected:
            raise ValueError("Specification mismatch")
    return {digest(content): content for content in files.values()}


def assess(xml, code):
    if not xml.exists():
        return ("BLOCKED" if code else "NOT_RUN"), {}
    suite = ElementTree.parse(xml).getroot()
    cases = {}
    for case in suite.findall("testcase"):
        name = case.attrib["name"]
        if case.get("classname") != SUITE or name in cases:
            return "BLOCKED", {}
        cases[name] = next((k for k in ("error", "skipped", "failure")
                            if case.find(k) is not None), "pass")
    if suite.get("name") != SUITE or len(cases) != int(suite.attrib["tests"]):
        return "BLOCKED", cases
    for key, tag in (("errors", "error"), ("failures", "failure"), ("skipped", "skipped")):
        if int(suite.attrib[key]) != list(cases.values()).count(tag):
            return "BLOCKED", cases
    if "error" in cases.values():
        return "BLOCKED", cases
    if "skipped" in cases.values():
        return "SKIPPED", cases
    if not REQUIRED.issubset(cases):
        return ("BLOCKED" if code else "NOT_RUN"), cases
    if "failure" in cases.values():
        return ("FAIL" if code == 1 else "BLOCKED"), cases
    return ("BLOCKED" if code else "PASS"), cases


def check_order(kind, daemon, prior):
    if [r["controlKind"] for r in prior] != list(ORDER[:ORDER.index(kind)]):
        raise ValueError("Supply preceding receipts in order")
    ids = [daemon] + [r["daemon"] for r in prior]
    if not all(ids) or len(set(ids)) != len(ids):
        raise ValueError("Use independent Docker daemons")
    for record in prior:
        row = ROWS[record["controlKind"]]
        if any(record[k] != row[k] for k in ("baseSha", "command", "patchSha256", "gateId")):
            raise ValueError("Incompatible receipt")
        if record["status"] not in ("PASS", "FAIL") or not REQUIRED.issubset(record["cases"]):
            raise ValueError("Incomplete preceding selection")
        outcomes = set(record["cases"].values())
        if not outcomes <= {"pass", "failure"} or (
                record["status"], record["exitCode"], "failure" in outcomes
        ) not in {("PASS", 0, False), ("FAIL", 1, True)}:
            raise ValueError("Contradictory receipt")
        if record["controlKind"] == "healthy" and record["status"] != "PASS":
            raise ValueError("Healthy selection did not pass")


def output(*cmd):
    return subprocess.check_output(cmd, text=True).strip()


IMAGES = ("confluentinc/cp-kafka:7.5.0", "pgvector/pgvector:pg15", "testcontainers/ryuk:0.12.0")


def environment():
    versions = {name: output("docker", "image", "inspect", "--format", "{{.Id}}", name)
                for name in IMAGES}
    versions["docker"] = output("docker", "version", "--format", "{{.Server.Version}}")
    versions["maven"] = output("mvn", "-v").splitlines()[0]
    versions["java"] = output("java", "--version").splitlines()[0]
    return versions


def run(args, files):
    row = ROWS[args.kind]
    socket = "unix:///var/run/docker.sock"
    if os.environ.get("DOCKER_CONTEXT") or os.environ.get("DOCKER_HOST", socket) != socket:
        raise ValueError("Use the disposable machine's default local socket")
    os.environ["DOCKER_HOST"] = socket
    daemon = output("docker", "info", "--format", "{{.ID}}")
    if output("docker", "ps", "-aq") or output("docker", "volume", "ls", "-q"):
        raise ValueError("Expected an empty disposable daemon")
    prior = [json.loads(p.read_text()) for p in args.prior]
    check_order(args.kind, daemon, prior)
    dest = args.output.resolve()
    if dest.is_relative_to(ROOT):
        raise ValueError("Use private storage outside the checkout")
    dest.mkdir(mode=0o700)
    record = {k: row[k] for k in ("baseSha", "taskId", "gateId", "controlKind",
                                  "command", "patchSha256", "expected")}
    record.update(daemon=daemon, status="BLOCKED", cases={}, durationMs=None, exitCode=None)
    try:
        record["environment"] = environment()
        if any(r["environment"] != record["environment"] for r in prior):
            raise ValueError("Runtime or Docker image mismatch")
        with tempfile.TemporaryDirectory(dir=dest) as temp:
            tree = Path(temp) / "base"
            subprocess.run(["git", "clone", "-q", "--no-local", "--no-checkout",
                            str(ROOT), str(tree)], check=True)
            subprocess.run(["git", "checkout", "-q", "--detach", BASE], cwd=tree, check=True)
            if output("git", "-C", str(tree), "status", "--porcelain"):
                raise ValueError("Dirty base")
            if args.kind != "healthy":
                subprocess.run(["git", "apply", "-"], cwd=tree,
                               input=files[row["patchSha256"]], check=True)
            started = time.monotonic()
            with (dest / "maven.log").open("xb") as log:
                code = subprocess.run(shlex.split(row["command"]), cwd=tree,
                                      stdout=log, stderr=subprocess.STDOUT).returncode
            record.update(exitCode=code, durationMs=round((time.monotonic() - started) * 1000))
            xml = tree / "services/recommendation-service/target/surefire-reports" / f"TEST-{SUITE}.xml"
            if xml.exists():
                xml.rename(dest / xml.name)
            verify_bundle(args.bundle)
            if output("docker", "info", "--format", "{{.ID}}") != daemon:
                raise ValueError("Docker daemon changed during execution")
            if record["environment"] != environment():
                raise ValueError("Runtime or Docker image changed")
            status, cases = assess(dest / xml.name, code)
            record.update(status=status, cases=cases)
    except Exception as exc:
        record["failureClass"] = type(exc).__name__
        raise
    finally:
        (dest / "receipt.json").write_text(json.dumps(record, indent=2) + "\n")
    print(status)
    return int(status != "PASS" or args.kind == "negative")


def main():
    os.umask(0o077)
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("bundle", type=Path)
    parser.add_argument("kind", choices=("verify", *ORDER))
    parser.add_argument("--output", type=Path)
    parser.add_argument("--prior", nargs="+", type=Path, default=[])
    args = parser.parse_args()
    files = verify_bundle(args.bundle)
    if args.kind == "verify":
        print("Bundle and specifications verified")
        return 0
    if not args.output:
        parser.error("--output required for execution")
    return run(args, files)


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    except (OSError, ValueError, KeyError, subprocess.CalledProcessError,
            ElementTree.ParseError, zipfile.BadZipFile) as exc:
        print(f"BLOCKED ({type(exc).__name__}): {exc}", file=sys.stderr)
        raise SystemExit(2) from exc
