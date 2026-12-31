"""Read-only assertions for the isolated Compose Book relay failure drill."""
import argparse
import json
import math
import subprocess
import time
from urllib.error import URLError
from urllib.parse import urlencode
from urllib.request import ProxyHandler, build_opener
from uuid import UUID

CLIENT = build_opener(ProxyHandler({}))


def metric(name):
    query = urlencode({"query": f'{name}{{job="catalog-service"}}'})
    with CLIENT.open("http://127.0.0.1:9090/api/v1/query?" + query, timeout=5) as response:
        rows = json.load(response)["data"]["result"]
    if len(rows) != 1:
        return None
    value = float(rows[0]["value"][1])
    return value if math.isfinite(value) else None


def state(event_id):
    sql = ("SELECT status, attempts, published_at IS NOT NULL FROM outbox_events "
           f"WHERE event_id='{UUID(str(event_id))}' AND topic='book-events'")
    command = ["docker", "compose", "exec", "-T", "postgres-catalog", "sh", "-ec",
               'psql -XAt -v ON_ERROR_STOP=1 -U "$POSTGRES_USER" -d catalog_db']
    return subprocess.run(command, input=sql + ";\n", text=True, capture_output=True,
                          check=True, timeout=10).stdout.strip()


def matches(phase, row, pending, failed, published):
    if None in (pending, failed, published):
        return False
    if phase == "clean":
        return not row and pending == failed == published == 0
    if not row:
        return False
    status, attempts, ack = row.split("|")
    if phase == "blocked":
        return (status in {"PENDING", "IN_FLIGHT"} and int(attempts) >= 1 and ack == "f"
                and pending == 1 and failed >= 1 and published == 0)
    return (phase == "recovered" and status == "PUBLISHED" and int(attempts) >= 2
            and ack == "t" and pending == 0 and failed >= 1 and published == 1)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("phase", choices=["clean", "blocked", "recovered"])
    parser.add_argument("event_id", type=UUID)
    args = parser.parse_args()
    deadline = time.monotonic() + 150
    while time.monotonic() < deadline:
        row = state(args.event_id)
        try:
            values = [metric("vellumhub_outbox_" + name)
                      for name in ("pending", "failed_total", "published_total")]
        except (URLError, TimeoutError):
            time.sleep(3)
            continue
        if matches(args.phase, row, *values):
            print(f"PASS {args.phase} pending={values[0]} failed={values[1]} published={values[2]}")
            return
        if args.phase == "blocked" and row.startswith("PUBLISHED|"):
            raise SystemExit("Cold writer published while Registry was stopped")
        time.sleep(3)
    raise SystemExit(f"Missing SQL or metric evidence for {args.phase}")


if __name__ == "__main__":
    main()
