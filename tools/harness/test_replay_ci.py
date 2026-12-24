import io
from pathlib import Path
import tarfile
import tempfile
import unittest

from evaluation.replay_ci import REQUIRED, SUITE, check_book, read_shard, verified_bytes


def shard(body, path="services/recommendation-service/target/surefire-reports/TEST-test.xml"):
    stream = io.BytesIO()
    with tarfile.open(fileobj=stream, mode="w") as tar:
        info = tarfile.TarInfo(path)
        info.size = len(body)
        tar.addfile(info, io.BytesIO(body))
    stream.seek(0)
    return stream


class ReplayTest(unittest.TestCase):
    def setUp(self):
        temp = tempfile.TemporaryDirectory()
        self.addCleanup(temp.cleanup)
        self.root = Path(temp.name)

    def test_reject_tampered_archive(self):
        path = self.root / "artifact.zip"
        path.write_bytes(b"replaced")
        with self.assertRaisesRegex(ValueError, "digest"):
            verified_bytes(path, "sha256:" + "0" * 64)

    def test_reject_archive_traversal(self):
        with self.assertRaisesRegex(ValueError, "entry"):
            read_shard(shard(b"", "../service/target/surefire-reports/TEST-x.xml"), self.root)

    def test_incomplete_skipped_or_failed_is_not_healthy(self):
        for tag in ("skipped", "failure", "error"):
            with self.subTest(tag=tag), self.assertRaises(ValueError):
                body = f'<testsuite tests="1"><testcase><{tag}/></testcase></testsuite>'
                read_shard(shard(body.encode()), self.root / tag)
        with self.assertRaises(ValueError):
            read_shard(shard(b'<testsuite tests="1"/>'), self.root)

    def test_require_each_method_once_in_the_right_class(self):
        rows = [(SUITE, method) for method in REQUIRED]
        for cases in (rows[:-1], rows + rows[:1], [("Other", name) for _, name in rows]):
            with self.assertRaises(ValueError):
                check_book(cases)

    def test_read_real_case_shape_without_exporting_properties(self):
        body = '<testsuite tests="3"><properties/>' + "".join(
            f'<testcase classname="{SUITE}" name="{name}"/>' for name in REQUIRED
        ) + "</testsuite>"
        self.assertEqual(3, check_book(read_shard(shard(body.encode()), self.root)))
