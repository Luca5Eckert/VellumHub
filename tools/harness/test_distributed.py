from pathlib import Path
import tempfile
import unittest
from xml.etree import ElementTree as ET

from evaluation.distributed import REQUIRED, ROWS, SUITE, assess, check_order


class DistributedTest(unittest.TestCase):
    def setUp(self):
        directory = tempfile.TemporaryDirectory()
        self.addCleanup(directory.cleanup)
        self.path = Path(directory.name) / "suite.xml"
        self.xml = ET.Element("testsuite", name=SUITE, tests=str(len(REQUIRED)),
                              errors="0", failures="0", skipped="0")
        for name in sorted(REQUIRED):
            ET.SubElement(self.xml, "testcase", classname=SUITE, name=name)

    def status(self, code=0):
        ET.ElementTree(self.xml).write(self.path)
        return assess(self.path, code)[0]

    def test_missing_report(self):
        self.assertEqual(assess(self.path, 0)[0], "NOT_RUN")
        self.assertEqual(assess(self.path, 1)[0], "BLOCKED")

    def test_all_book_cases_and_successful_process_required(self):
        self.assertEqual(self.status(), "PASS")
        self.assertEqual(self.status(1), "BLOCKED")
        self.xml[0].set("name", "unrelated")
        self.assertEqual(self.status(), "NOT_RUN")

    def test_duplicate_or_foreign_case(self):
        self.xml[0].set("name", self.xml[1].get("name"))
        self.assertEqual(self.status(), "BLOCKED")
        self.xml[0].set("classname", "unrelated")
        self.assertEqual(self.status(), "BLOCKED")

    def test_inconsistent_totals(self):
        self.xml.set("tests", "99")
        self.assertEqual(self.status(), "BLOCKED")

    def test_failure_is_not_a_detection_verdict(self):
        ET.SubElement(self.xml[0], "failure")
        self.assertEqual(self.status(1), "BLOCKED")
        self.xml.set("failures", "1")
        self.assertEqual(self.status(1), "FAIL")
        self.assertEqual(self.status(), "BLOCKED")

    def test_error_and_skip(self):
        ET.SubElement(self.xml[0], "skipped")
        self.xml.set("skipped", "1")
        self.assertEqual(self.status(), "SKIPPED")
        ET.SubElement(self.xml[1], "error")
        self.xml.set("errors", "1")
        self.assertEqual(self.status(1), "BLOCKED")

    def test_order_and_isolation(self):
        healthy = dict(ROWS["healthy"], daemon="a", exitCode=0, status="PASS",
                       cases=dict.fromkeys(REQUIRED, "pass"))
        negative = dict(ROWS["negative"], daemon="b", exitCode=1, status="FAIL",
                        cases=dict.fromkeys(REQUIRED, "failure"))
        check_order("healthy", "a", [])
        check_order("negative", "b", [healthy])
        check_order("benign", "c", [healthy, negative])
        for host, receipts in [
            ("a", [healthy, negative]), ("b", [healthy, negative]),
            ("c", [healthy]), ("c", [negative, healthy]),
            ("c", [dict(healthy, status="BLOCKED"), negative]),
            ("c", [dict(healthy, baseSha="other"), negative]),
            ("c", [healthy, dict(negative, patchSha256=None)]),
            ("c", [healthy, dict(negative, cases={})]),
            ("c", [healthy, dict(negative, exitCode=0)]),
        ]:
            with self.subTest(host=host, count=len(receipts)), self.assertRaises(ValueError):
                check_order("benign", host, receipts)
