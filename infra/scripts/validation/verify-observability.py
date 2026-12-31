#!/usr/bin/env python3
"""Verify the local Compose observability profile without printing telemetry payloads."""

import argparse
import base64
from http.client import HTTPException
import json
import os
from pathlib import Path
import re
import secrets
import subprocess
import sys
import time
from urllib.error import HTTPError
from urllib.parse import urlencode
from urllib.request import ProxyHandler, Request, build_opener


SERVICES = (
    "auth-service", "gateway-service", "user-service", "catalog-service",
    "engagement-service", "recommendation-service",
)
ROOT = Path(__file__).resolve().parents[3]
OPENER = build_opener(ProxyHandler({}))


class CheckFailed(Exception):
    pass


def get(port, path, *, query=None, headers=None, data=None, expected=200):
    url = f"http://127.0.0.1:{port}{path}"
    if query:
        url += "?" + urlencode(query)
    try:
        with OPENER.open(Request(url, data=data, headers=headers or {}), timeout=3) as response:
            status, body = response.status, response.read()
    except HTTPError as error:
        with error:
            status = error.code
        body = b""
    if status != expected:
        raise CheckFailed(f"{port}{path} returned HTTP {status}, expected {expected}")
    return body


def read_json(port, path, **options):
    return json.loads(get(port, path, **options))


def verify_metrics(services):
    targets = read_json(9090, "/api/v1/targets")["data"]["activeTargets"]
    healthy = {
        target["labels"]["job"] for target in targets
        if target["health"] == "up" and target["scrapeUrl"] ==
        "http://{}:{}/actuator/prometheus".format(target["labels"]["job"],
                                                  9001 if target["labels"]["job"] == "auth-service" else 8080)
    }
    missing = sorted(set(services) - healthy)
    if missing:
        raise CheckFailed("scrapes not UP: " + ", ".join(missing))


class LokiIngestionProbe:
    def __init__(self):
        self.marker = "vellumhub-probe-" + secrets.token_hex(16)
        self.sent_at = None

    def verify(self):
        if self.sent_at is None:
            sent_at = time.time_ns()
            stream = {"stream": {"service": "observability-probe"},
                      "values": [[str(sent_at), self.marker]]}
            get(3100, "/loki/api/v1/push", data=json.dumps({"streams": [stream]}).encode(),
                headers={"Content-Type": "application/json"}, expected=204)
            self.sent_at = sent_at

        response = read_json(3100, "/loki/api/v1/query_range", query={
            "query": f'{{service="observability-probe"}} |= "{self.marker}"',
            "start": self.sent_at - 1, "end": time.time_ns(), "limit": 1,
        })
        if not any(line == self.marker for entry in response["data"]["result"]
                   for _, line in entry["values"]):
            raise CheckFailed("Loki did not return the synthetic log after accepting the write")


def verify_service_logs(services, lookback_minutes):
    end_ns = time.time_ns()
    start_ns = end_ns - lookback_minutes * 60 * 1_000_000_000
    missing = []
    for service in services:
        data = read_json(3100, "/loki/api/v1/query_range", query={
            "query": f'{{service="{service}"}}', "start": start_ns, "end": end_ns, "limit": 1,
        })
        if not any(stream["values"] for stream in data["data"]["result"]):
            missing.append(service)
    if missing:
        raise CheckFailed("no recent log lines: " + ", ".join(missing))


def verify_grafana():
    user = os.getenv("GRAFANA_USER", "admin")
    password = os.getenv("GRAFANA_PASSWORD", "admin")
    basic = base64.b64encode(f"{user}:{password}".encode()).decode()
    headers = {"Authorization": f"Basic {basic}"}
    sources = read_json(3002, "/api/datasources", headers=headers)
    invalid = sorted({"prometheus", "loki", "tempo"} - {source["uid"] for source in sources})
    if invalid:
        raise CheckFailed("unprovisioned data sources: " + ", ".join(invalid))
    dashboards = read_json(3002, "/api/search", query={"type": "dash-db"}, headers=headers)
    definitions = ROOT / "infra/observability/grafana/provisioning/dashboards/json"
    expected = {json.loads(path.read_text())["uid"] for path in definitions.glob("*.json")}
    invalid = sorted(expected - {dashboard["uid"] for dashboard in dashboards})
    if invalid:
        raise CheckFailed("unprovisioned dashboards: " + ", ".join(invalid))


def verify_containers(services):
    result = subprocess.run(["docker", "compose", "--profile", "observability",
                             "ps", "--services", "--status", "running"],
                            cwd=ROOT, capture_output=True, text=True, timeout=10)
    required = set(services) | {"prometheus", "loki", "tempo", "alloy", "grafana"}
    missing = required - set(result.stdout.splitlines())
    if result.returncode or missing:
        raise CheckFailed("Compose inventory failed or missing: " + ", ".join(sorted(missing)))


def verify_alerts():
    rules = read_json(9090, "/api/v1/rules", query={"type": "alert"})["data"]["groups"]
    directory = ROOT / "infra/observability/prometheus/rules"
    expected = {name for path in directory.glob("*.yml")
                for name in re.findall(r"(?m)^\s*- alert: (\w+)", path.read_text())}
    loaded = {r["name"] for group in rules for r in group["rules"] if r.get("health") == "ok"}
    if not expected or expected - loaded:
        raise CheckFailed("Missing or unhealthy alert rules: " + ", ".join(sorted(expected - loaded)))


def evidence(service, fragment, start):
    streams = read_json(3100, "/loki/api/v1/query_range", query={
        "query": f'{{service="{service}"}} |= "{fragment}"',
        "start": start, "end": time.time_ns(), "limit": 100,
    })["data"]["result"]
    lines = [line for stream in streams for _, line in stream["values"] if fragment in line]
    if not lines:
        raise CheckFailed("Awaiting matching application log")
    if any(re.search(r"(?i)bearer +\S+|eyJ[\w-]+\.[\w-]+\.[\w-]+|(?:password|secret|access_token)[^a-z]+\w+", line)
           for line in lines):
        raise SystemExit("FAIL possible secret in matching application log (suppressed)")
    return lines


def has_spans(trace):
    return any(scope.get("spans") for key in ("batches", "resourceSpans")
               for batch in trace.get(key, [])
               for field in ("scopeSpans", "instrumentationLibrarySpans")
               for scope in batch.get(field, []))


class BookProbe:
    def __init__(self):
        self.baseline = None

    def counter(self):
        query = ('vellumhub_kafka_events_consumed_total{job="recommendation-service",'
                 'topic="book-events",consumer_group="recommendation-service-book-avro",result="success"}')
        series = read_json(9090, "/api/v1/query", query={"query": query})["data"]["result"]
        allowed = {"__name__", "job", "instance", "service", "application", "topic",
                   "event_type", "consumer_group", "result", "environment"}
        if any(set(row["metric"]) - allowed for row in series):
            raise CheckFailed("Unexpected Kafka metric label")
        return sum(float(row["value"][1]) for row in series)

    def verify(self):
        if self.baseline is None:
            verify_metrics(["recommendation-service"])
            self.baseline = self.counter()
            self.start = time.time_ns()
            print("READY Create or update one disposable Catalog book now", flush=True)
        if self.counter() <= self.baseline:
            raise CheckFailed("Awaiting Book consumption counter increase")
        lines = evidence("recommendation-service", "operation=book_projection_applied", self.start)
        expected = os.getenv("OBS_BOOK_EVENT_ID")
        for line in lines:
            if expected and "eventId=" + expected + "," not in line:
                continue
            trace_id = json.loads(line).get("trace_id", "")
            if re.fullmatch("[0-9a-f]{32}", trace_id):
                trace = read_json(3200, "/api/traces/" + trace_id, headers={"Accept": "application/json"})
                if has_spans(trace):
                    print("Book consumer trace " + trace_id, flush=True)
                    return
        raise CheckFailed("No Book projection trace in Tempo")


class GatewayProbe:
    def __init__(self, correlate=False):
        self.correlate = correlate
        self.trace_id = secrets.token_hex(16)
        self.parent_id = secrets.token_hex(8)
        self.baseline = None

    def counter(self):
        expression = 'sum(http_server_requests_seconds_count{job="gateway-service",status="401"})'
        result = read_json(9090, "/api/v1/query", query={"query": expression})["data"]["result"]
        return float(result[0]["value"][1]) if result else 0

    def verify(self):
        if self.baseline is None:
            self.start = time.time_ns()
            baseline = self.counter()
            get(8080, "/api/v1/users/me", expected=401, headers={
                "traceparent": f"00-{self.trace_id}-{self.parent_id}-01",
            })
            self.baseline = baseline
        trace = read_json(3200, f"/api/traces/{self.trace_id}", headers={"Accept": "application/json"})
        if not has_spans(trace):
            raise CheckFailed("Tempo returned no spans for the Gateway probe")
        if self.counter() <= self.baseline:
            raise CheckFailed("Prometheus has not observed the Gateway 401 counter increase")
        if self.correlate:
            evidence("gateway-service", self.trace_id, self.start)
            print("Gateway trace " + self.trace_id, flush=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--services", choices=SERVICES, nargs="+", default=SERVICES,
                        help="services that must have working scrapes and logs; default: all six")
    parser.add_argument("--timeout", type=int, default=120, help="polling deadline in seconds")
    parser.add_argument("--lookback-minutes", type=int, default=30, help="window for Loki logs")
    parser.add_argument("--e2e", action="store_true", help="require Compose, correlated logs and a new Book event")
    args = parser.parse_args()
    if args.e2e and set(args.services) != set(SERVICES):
        parser.error("--e2e requires the full stack")
    if args.timeout <= 0 or args.lookback_minutes <= 0:
        parser.error("--timeout and --lookback-minutes must be positive")

    print("Services in scope: " + ", ".join(args.services), flush=True)
    pending = {
        "Prometheus ready": lambda: get(9090, "/-/ready"),
        "Loki ready": lambda: get(3100, "/ready"),
        "Loki ingestion and query": LokiIngestionProbe().verify,
        "Tempo ready": lambda: get(3200, "/ready"),
        "Alloy ready": lambda: get(12345, "/-/ready"),
        "Grafana ready": lambda: get(3002, "/api/health"),
        "Prometheus application scrapes": lambda: verify_metrics(args.services),
        "Grafana data sources and dashboards": verify_grafana,
        "Loki application logs": lambda: verify_service_logs(args.services, args.lookback_minutes),
    }
    if args.e2e:
        pending["Compose containers"] = lambda: verify_containers(args.services)
        pending["Prometheus alerts"] = verify_alerts
        pending["Kafka Book consumption, projection log and trace"] = BookProbe().verify
    if "gateway-service" in args.services:
        pending["Gateway HTTP trace and metric"] = GatewayProbe(args.e2e).verify

    deadline = time.monotonic() + args.timeout
    while pending:
        failed = {}
        for name, probe in list(pending.items()):
            try:
                probe()
            except (CheckFailed, OSError, HTTPException, KeyError, ValueError, subprocess.TimeoutExpired) as error:
                failed[name] = str(error)
            else:
                print(f"OK {name}", flush=True)
                del pending[name]
        if not pending:
            return 0
        if time.monotonic() >= deadline:
            for name, reason in failed.items():
                print(f"FAIL {name}: {reason}", file=sys.stderr)
            return 1
        time.sleep(min(3, max(0, deadline - time.monotonic())))


if __name__ == "__main__":
    sys.exit(main())
