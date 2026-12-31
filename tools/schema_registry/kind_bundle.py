"""Build the deterministic files mounted by the local Registry bootstrap sidecar."""
import json
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[2]
OUTPUT = ROOT / "deploy/kubernetes/overlays/local/registry-files.json"


def render():
    manifest = "infra/schema-registry/contracts.json"
    paths = {manifest, "tools/schema_registry/registry_gate.py",
             "tools/schema_registry/wait_ready.py", "tools/schema_registry/bootstrap.sh"}
    for item in json.loads((ROOT / manifest).read_text())["subjects"]:
        paths.update(version["file"] for version in item["versions"])
        paths.update([item["positive"], item["negative"]])
    return json.dumps({path: (ROOT / path).read_text() for path in sorted(paths)}, indent=2) + "\n"


if __name__ == "__main__":
    if "--check" in sys.argv:
        if OUTPUT.read_text() != render():
            raise SystemExit("Regenerate the Kind bundle with python3 tools/schema_registry/kind_bundle.py")
    else:
        OUTPUT.write_text(render())
