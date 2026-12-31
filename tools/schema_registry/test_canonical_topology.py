"""Keep application startup and broker authorization aligned with approved writers."""
import collections
import json
from pathlib import Path
import unittest

import yaml

ROOT = Path(__file__).resolve().parents[2]
REGISTRY = "http://schema-registry:8080/apis/ccompat/v7"
STREAMS = {
    "book-events": "BOOK",
    "reading-progress-events": "READING_PROGRESS",
    "engagement.ratings.v1": "ENGAGEMENT",
    "engagement.reactions.v1": "ENGAGEMENT",
    "user-preference-events": "USER_PREFERENCE",
}


class CanonicalTopologyTest(unittest.TestCase):
    def setUp(self):
        self.policy = json.loads((ROOT / "infra/kafka/acl-policy.json").read_text())

    def test_every_record_has_one_subject_and_every_topic_one_writer(self):
        subjects = json.loads((ROOT / "infra/schema-registry/contracts.json").read_text())["subjects"]
        self.assertEqual(set(STREAMS), {item["topic"] for item in subjects})
        schemas = ROOT / "lib/kafka-contracts/src/main/avro"
        expected = collections.Counter(str(path.relative_to(ROOT)) for path in schemas.glob("*.avsc"))
        self.assertEqual(expected, collections.Counter(item["versions"][-1]["file"] for item in subjects))
        writers = collections.Counter(topic for rights in self.policy.values() for topic in rights["publish"])
        self.assertEqual(collections.Counter(STREAMS.keys()), writers)
        self.assertEqual(set(STREAMS), {t for r in self.policy.values() for t in r["subscribe"]})

    def test_every_client_waits_for_registry_and_has_all_required_endpoints(self):
        compose = yaml.safe_load((ROOT / "compose.yaml").read_text())["services"]
        local = ROOT / "deploy/kubernetes/overlays/local"
        for principal, rights in self.policy.items():
            with self.subTest(principal=principal):
                app = compose[principal.replace("_", "-")]
                self.assertEqual("service_completed_successfully",
                                 app["depends_on"]["registry-bootstrap"]["condition"])
                required = {STREAMS[t] + "_AVRO_REGISTRY_URL" for t in rights["publish"] + rights["subscribe"]}
                patch = json.loads((local / (principal.removesuffix("_service") + ".json")).read_text())
                env = {op["value"]["name"]: op["value"]["value"] for op in patch if "/env/" in op["path"]}
                init = [c for op in patch if op["path"].endswith("/initContainers") for c in op["value"]]
                self.assertTrue(any(REGISTRY + "/subjects" in " ".join(c["command"]) for c in init))
                for name in required:
                    self.assertEqual(REGISTRY, env[name])
                    self.assertEqual(REGISTRY, app["environment"][name])
