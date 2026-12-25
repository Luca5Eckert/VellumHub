#!/bin/sh
set -eu

k() { /usr/local/bin/k3s kubectl -n vellumhub "$@"; }

mountpoint -q /var/lib/rancher/k3s
systemctl is-active --quiet k3s
k wait node/vellumhub-staging --for=condition=Ready --timeout=90s
/usr/local/bin/k3s kubectl -n kube-system rollout status deployment/traefik --timeout=90s

# Validate the entire operation before mutating the first deployment. A missing
# ENV_VAR (including on an outdated SSM agent) fails closed.
images() {
  phase="$1"
  for service in auth gateway user catalog engagement recommendation; do
    digest="$(printenv "SSM_${service}Digest")" || exit 1
    printf '%s\n' "$digest" | grep -Eq '^sha256:[a-f0-9]{64}$'
    image="ghcr.io/luca5eckert/vellumhub-$service@$digest"
    if [ "$phase" = validate ]; then
      k set image "deployment/$service-service" "$service-service=$image" --dry-run=server
    else
      k set image "deployment/$service-service" "$service-service=$image"
    fi
  done
}

images validate
images apply
for service in auth gateway user catalog engagement recommendation; do
  k rollout status "deployment/$service-service" --timeout=3m
done

# Use settings already applied by the operator. The caller supplies only digests.
issuer="$(k get configmap vellumhub-config -o jsonpath='{.data.JWT_ISSUER}')"
api_host="$(k get ingress gateway-service -o jsonpath='{.spec.rules[0].host}')"
auth_host="${issuer#https://}"
[ "$issuer" = "https://$auth_host" ]
# Check both hostnames independently before passing them to curl.
printf '%s\n' "$auth_host" | grep -Ex '[a-z0-9.-]+' >/dev/null
printf '%s\n' "$api_host" | grep -Ex '[a-z0-9.-]+' >/dev/null
/usr/local/bin/k3s kubectl -n kube-system port-forward --address 127.0.0.1 service/traefik 18443:443 >/dev/null 2>&1 &
forward_pid=$!
trap 'kill "$forward_pid" 2>/dev/null || true' EXIT

curl -fsS --retry 10 --retry-all-errors --retry-delay 2 --connect-timeout 3 --max-time 8 \
  --connect-to "$auth_host:443:127.0.0.1:18443" "$issuer/.well-known/openid-configuration" \
  | python3 -c 'import json,sys; sys.exit(json.load(sys.stdin)["issuer"] != sys.argv[1])' "$issuer"
status="$(curl -sS --connect-timeout 5 --max-time 10 -o /dev/null -w '%{http_code}' \
  --connect-to "$api_host:443:127.0.0.1:18443" "https://$api_host/api/v1/users/me")"
[ "$status" = 401 ]
