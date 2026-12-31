import unittest
from unittest.mock import patch

from registry_recovery import matches, metric, state


class RecoveryTest(unittest.TestCase):
    def test_require_clean_project(self):
        self.assertTrue(matches("clean", "", 0, 0, 0))
        self.assertFalse(matches("clean", "", None, 0, 0))
        self.assertFalse(matches("clean", "", 0, 0, 1))

    def test_failure_requires_backlog_and_failed_attempt(self):
        self.assertTrue(matches("blocked", "PENDING|1|f", 1, 1, 0))
        self.assertFalse(matches("blocked", "IN_FLIGHT|1|f", 1, 0, 0))
        self.assertFalse(matches("blocked", "PENDING|1|f", 0, 1, 0))
        self.assertFalse(matches("blocked", "PUBLISHED|1|t", 1, 1, 0))

    def test_recovery_requires_retry_ack_drain_and_one_publication(self):
        self.assertTrue(matches("recovered", "PUBLISHED|2|t", 0, 1, 1))
        for row, pending, published in [("PUBLISHED|1|t", 0, 1), ("PUBLISHED|2|f", 0, 1),
                                        ("", 0, 1), ("PUBLISHED|2|t", 1, 1), ("PUBLISHED|2|t", 0, 2)]:
            self.assertFalse(matches("recovered", row, pending, 1, published))

    @patch("registry_recovery.CLIENT.open")
    @patch("registry_recovery.json.load")
    def test_reject_ambiguous_targets_and_nan(self, read, _):
        for rows in [[], [{}, {}], [{"value": [0, "NaN"]}]]:
            read.return_value = {"data": {"result": rows}}
            self.assertIsNone(metric("vellumhub_outbox_pending"))

    @patch("registry_recovery.subprocess.run")
    def test_reject_invalid_id_before_sql(self, run):
        with self.assertRaises(ValueError):
            state("invalid")
        run.assert_not_called()
