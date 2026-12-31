#!/bin/sh
set -eu
url=http://127.0.0.1:8080
python3 tools/schema_registry/wait_ready.py "$url/apis/ccompat/v7/subjects"
python3 tools/schema_registry/registry_gate.py publish --url "$url" --ephemeral --state /tmp/ids.json
python3 tools/schema_registry/registry_gate.py verify --url "$url" --state /tmp/ids.json
python3 tools/schema_registry/registry_gate.py negative --url "$url"
