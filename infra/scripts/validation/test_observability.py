import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch

spec = importlib.util.spec_from_file_location("obs", Path(__file__).with_name("verify-observability.py"))
obs = importlib.util.module_from_spec(spec)
spec.loader.exec_module(obs)


class ObservabilityTest(unittest.TestCase):
    @patch.object(obs, "read_json")
    def test_wrong_scrape_host(self, read):
        read.return_value = {"data": {"activeTargets": [
            {"labels": {"job": "gateway-service"}, "health": "up",
             "scrapeUrl": "http://wrong:8080/actuator/prometheus"}]}}
        with self.assertRaises(obs.CheckFailed):
            obs.verify_metrics(["gateway-service"])

    @patch.object(obs, "read_json")
    def test_only_correlated_safe_logs(self, read):
        for line, error in [("unrelated", obs.CheckFailed), ("probe Bearer dummy", SystemExit)]:
            read.return_value = {"data": {"result": [{"values": [["1", line]]}]}}
            with self.assertRaises(error):
                obs.evidence("gateway-service", "probe", 1)

    @patch.object(obs, "read_json")
    def test_unknown_label_rejected(self, read):
        read.return_value = {"data": {"result": [{"metric": {"book_id": "1"}, "value": [1, "1"]}]}}
        with self.assertRaises(obs.CheckFailed):
            obs.BookProbe().counter()

    @patch.object(obs, "read_json", return_value={"data": {"groups": []}})
    def test_no_rules(self, _):
        with self.assertRaises(obs.CheckFailed):
            obs.verify_alerts()

    @patch.object(obs, "verify_metrics")
    @patch.object(obs.BookProbe, "counter", side_effect=[10, 10, 11, 11])
    @patch.object(obs, "evidence", return_value=['{"trace_id":"0123456789abcdef0123456789abcdef"}'])
    @patch.object(obs, "read_json", side_effect=[{}, {"batches": [{"scopeSpans": [{"spans": [{"name": "consume"}]}]}]}])
    def test_requires_new_counter_and_trace(self, read, logs, *_):
        probe = obs.BookProbe()
        with self.assertRaisesRegex(obs.CheckFailed, "counter"):
            probe.verify()
        logs.assert_not_called()
        with self.assertRaisesRegex(obs.CheckFailed, "trace"):
            probe.verify()
        probe.verify()
        self.assertEqual(2, read.call_count)

    @patch.dict("os.environ", {"OBS_BOOK_EVENT_ID": "expected"})
    @patch.object(obs.BookProbe, "counter", return_value=11)
    @patch.object(obs, "evidence", return_value=[
        '{"message":"eventId=other,","trace_id":"0123456789abcdef0123456789abcdef"}'])
    @patch.object(obs, "read_json")
    def test_unrelated_projection_cannot_satisfy_book_probe(self, read, *_):
        probe = obs.BookProbe()
        probe.baseline = 10
        probe.start = 1
        with self.assertRaisesRegex(obs.CheckFailed, "trace"):
            probe.verify()
        read.assert_not_called()

    def test_empty_trace_is_not_evidence(self):
        self.assertFalse(obs.has_spans({"batches": [{"scopeSpans": [{"spans": []}]}]}))
        self.assertTrue(obs.has_spans({"resourceSpans": [{"scopeSpans": [{"spans": [{"name": "consume"}]}]}]}))
