"""Exercise the release identity checks independently of AWS and Kubernetes."""
import importlib.util
from pathlib import Path
import unittest

spec = importlib.util.spec_from_file_location(
    "aws_staging", Path(__file__).with_name("render-aws-staging.py"))
render = importlib.util.module_from_spec(spec)
spec.loader.exec_module(render)


class ReleaseManifestTests(unittest.TestCase):
    def setUp(self):
        self.sha = "a" * 40
        self.digest = "sha256:" + "b" * 64
        self.manifest = {
            "schema_version": 1, "source_sha": self.sha, "status": "COMPLETE",
            "services": {
                service: {
                    "image": f"ghcr.io/luca5eckert/vellumhub-{service}",
                    "reference": f"ghcr.io/luca5eckert/vellumhub-{service}@{self.digest}",
                    "registry_manifest_digest": self.digest,
                } for service in render.APP_SERVICES
            },
        }

    def test_registry_access_is_scoped_to_the_four_kafka_clients(self):
        policies = {p["metadata"]["name"]: p["spec"] for p in render.network_policies(registry=True)}
        self.assertEqual({name for name in policies if name.endswith("-to-schema-registry")},
                         {f"aws-{name}-to-schema-registry" for name in ("catalog", "user", "engagement", "recommendation")})
        selector = {"matchLabels": {"app.kubernetes.io/name": "registry-postgres"}}
        self.assertEqual(policies["aws-registry-db"]["podSelector"], selector)
        self.assertEqual(policies["aws-registry-egress"]["egress"],
                         [{"to": [{"podSelector": selector}], "ports": [{"port": 5432, "protocol": "TCP"}]}])

    def test_validates_the_release_set(self):
        images = render.release_images(self.manifest, self.sha)
        self.assertEqual(len(images), 6)
        self.assertTrue(all(image["digest"] == self.digest for image in images))

    def test_rejects_another_commit(self):
        with self.assertRaisesRegex(ValueError, "another commit"):
            render.release_images(self.manifest, "c" * 40)

    def test_rejects_missing_service(self):
        del self.manifest["services"]["auth"]
        with self.assertRaisesRegex(ValueError, "exactly the six"):
            render.release_images(self.manifest, self.sha)

    def test_rejects_wrong_image_repository(self):
        self.manifest["services"]["auth"]["image"] = "ghcr.io/example/auth"
        with self.assertRaisesRegex(ValueError, "invalid release image"):
            render.release_images(self.manifest, self.sha)


if __name__ == "__main__":
    unittest.main()
