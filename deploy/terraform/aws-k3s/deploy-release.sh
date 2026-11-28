#!/usr/bin/env bash
# Apply an already validated, secret-free manifest to one SSM-managed K3s node.
set -euo pipefail
region="${1:?Usage: deploy-release.sh AWS_REGION INSTANCE_ID MANIFEST}"
instance="${2:?Usage: deploy-release.sh AWS_REGION INSTANCE_ID MANIFEST}"
manifest="${3:?Usage: deploy-release.sh AWS_REGION INSTANCE_ID MANIFEST}"
auth_host="${4:?Supply the Auth hostname}"
api_host="${5:?Supply the Gateway hostname}"
[[ "$auth_host" =~ ^[a-z0-9.-]+$ && "$api_host" =~ ^[a-z0-9.-]+$ ]]
payload="$(gzip -c -- "$manifest" | base64 -w0)"
# Run Command has a bounded payload. Reject growth before sending a partial deployment.
[[ "${#payload}" -le 16000 ]] || { echo "Compressed manifest exceeds the SSM payload budget" >&2; exit 1; }

work="$(mktemp -d)"
trap 'rm -rf "$work"' EXIT
{
  printf "auth_host='%s'\napi_host='%s'\n" "$auth_host" "$api_host"
  cat <<'REMOTE'
set -eu
umask 077
manifest="$(mktemp)"
trap 'if [ -n "${forward_pid:-}" ]; then kill "$forward_pid" 2>/dev/null || true; fi; rm -f "$manifest"' EXIT
k() { /usr/local/bin/k3s kubectl "$@"; }
k get namespace vellumhub >/dev/null
for name in vellumhub-secrets vellumhub-jwt-private vellumhub-aws-tls; do
  k -n vellumhub get secret "$name" -o name >/dev/null
done
k -n vellumhub get configmap vellumhub-jwt-public -o name >/dev/null
REMOTE
  printf "printf '%%s' '%s' | base64 -d | gzip -d >\"\$manifest\"\n" "$payload"
  cat <<'REMOTE'
k apply --dry-run=server -f "$manifest"
k apply -f "$manifest"
k -n vellumhub wait statefulset --all --for=jsonpath='{.status.readyReplicas}'=1 --timeout=8m
for name in auth gateway user catalog engagement recommendation; do
  k -n vellumhub rollout status "deployment/$name-service" --timeout=3m
done
# Use the target's Traefik service so GitHub-hosted runners need no ingress allowance.
# Curl still verifies the certificate and the actual URL's hostname.
k -n kube-system port-forward --address 127.0.0.1 service/traefik 18443:443 >/dev/null 2>&1 &
forward_pid=$!
issuer="https://$auth_host"
deadline=20
while [ "$deadline" -gt 0 ]; do
  if discovery="$(curl -fsS --connect-timeout 3 --max-time 8 \
    --connect-to "$auth_host:443:127.0.0.1:18443" "$issuer/.well-known/openid-configuration")"; then
    printf '%s' "$discovery" | python3 -c       'import json,sys; sys.exit(json.load(sys.stdin)["issuer"] != sys.argv[1])' "$issuer"
    break
  fi
  deadline=$((deadline - 1))
  sleep 2
done
[ "$deadline" -gt 0 ]
status="$(curl -sS --connect-timeout 5 --max-time 10 -o /dev/null -w '%{http_code}' \
  --connect-to "$api_host:443:127.0.0.1:18443" "https://$api_host/api/v1/users/me")"
[ "$status" = 401 ]
REMOTE
} >"$work/remote.sh"
jq -Rs '{commands:[.],executionTimeout:["1200"]}' "$work/remote.sh" >"$work/parameters.json"

ssm=(aws --region "$region" ssm)
command_id="$("${ssm[@]}" send-command --instance-ids "$instance" \
  --document-name AWS-RunShellScript --parameters "file://$work/parameters.json" \
  --query 'Command.CommandId' --output text)"
echo "SSM deployment command $command_id"
for _ in $(seq 1 155); do
  status="$("${ssm[@]}" list-command-invocations --command-id "$command_id" \
    --instance-id "$instance" --query 'CommandInvocations[0].Status' --output text)"
  case "$status" in
    Success) echo "All VellumHub deployments rolled out"; exit 0 ;;
    Failed|Cancelled|TimedOut|Cancelling) echo "SSM deployment ended as $status" >&2; exit 1 ;;
  esac
  sleep 8
done
echo "SSM deployment did not finish within the polling deadline" >&2
exit 1
