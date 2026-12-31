#!/usr/bin/env python3
"""Render the rehearsed single-node overlay with real HTTPS hosts and callback."""
import argparse
from ipaddress import ip_address
import json
from pathlib import Path
import re
import shutil
import subprocess
import tempfile
from urllib.parse import urlsplit


def domain(value):
    try:
        ip_address(value)
    except ValueError:
        pass
    else:
        raise argparse.ArgumentTypeError("Ingress requires a DNS hostname, not an IP address")
    labels = value.split(".")
    if (
        len(value) > 253
        or len(labels) < 2
        or not any(char.isalpha() for char in labels[-1])
        or not all(re.fullmatch(r"[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?", label) for label in labels)
        or labels[-1] in {"example", "invalid", "local", "localhost", "test"}
    ):
        raise argparse.ArgumentTypeError("supply a real lowercase DNS hostname")
    return value


def callback_url(value):
    try:
        parsed = urlsplit(value)
        domain(parsed.netloc)
    except (ValueError, argparse.ArgumentTypeError):
        raise argparse.ArgumentTypeError("supply an HTTPS callback on a real DNS hostname") from None
    if parsed.scheme != "https" or not re.fullmatch(r"/[A-Za-z0-9_./~-]+", parsed.path):
        raise argparse.ArgumentTypeError("supply an HTTPS callback with a path")
    if parsed.fragment or parsed.query or value != f"https://{parsed.netloc}{parsed.path}":
        raise argparse.ArgumentTypeError("the HTTPS callback must not contain a query or fragment")
    return value



APP_SERVICES = ("auth", "gateway", "user", "catalog", "engagement", "recommendation")


def network_policies(*, registry=False):
    def pod(name):
        label = "app.kubernetes.io/name" if name.endswith("-service") or name in {"schema-registry", "registry-postgres"} else "app"
        return {"podSelector": {"matchLabels": {label: name}}}

    def policy(name, selector, rules):
        return {
            "apiVersion": "networking.k8s.io/v1",
            "kind": "NetworkPolicy",
            "metadata": {"name": name, "namespace": "vellumhub"},
            "spec": {"podSelector": selector, "policyTypes": [kind.title() for kind in rules], **rules},
        }

    yield policy("aws-default-deny", {}, {"ingress": [], "egress": []})
    kube_system = {"namespaceSelector": {"matchLabels": {"kubernetes.io/metadata.name": "kube-system"}}}
    yield policy("aws-dns", {}, {"egress": [{
        "to": [{**kube_system, "podSelector": {"matchLabels": {"k8s-app": "kube-dns"}}}],
        "ports": [{"port": 53, "protocol": protocol} for protocol in ("UDP", "TCP")],
    }]})

    def port(number):
        return [{"port": number, "protocol": "TCP"}]

    for service, number in (("auth-service", 9000), ("gateway-service", 8080)):
        yield policy(f"aws-ingress-{service}", pod(service)["podSelector"], {"ingress": [{
            "from": [{**kube_system, "podSelector": {"matchLabels": {"app.kubernetes.io/name": "traefik"}}}],
            "ports": port(number),
        }]})

    dependencies = {
        "auth": [("user-service", 8080), ("auth-postgres", 5432)],
        "gateway": [("redis", 6379), *[(f"{name}-service", 8080) for name in APP_SERVICES[2:]]],
    }
    for name in APP_SERVICES[2:]:
        dependencies[name] = [(f"{name}-postgres", 5432), ("kafka", 9092)]
    if registry:
        for client in APP_SERVICES[2:]:
            dependencies[client].append(("schema-registry", 8080))
        yield policy("aws-registry-egress", pod("schema-registry")["podSelector"], {"egress": [{
            "to": [pod("registry-postgres")], "ports": port(5432),
        }]})
        yield policy("aws-registry-db", pod("registry-postgres")["podSelector"], {"ingress": [{
            "from": [pod("schema-registry")], "ports": port(5432),
        }]})
    for name in ("catalog", "recommendation"):
        dependencies[name].append(("redis-recommendation-cache", 6379))
    for source, targets in dependencies.items():
        sender = f"{source}-service"
        if source != "auth":
            targets.append(("auth-service", 9000))
        yield policy(f"aws-egress-{source}", pod(sender)["podSelector"], {"egress": [
            {"to": [pod(target)], "ports": port(number)} for target, number in targets
        ]})
        for target, number in targets:
            yield policy(f"aws-{source}-to-{target}", pod(target)["podSelector"], {"ingress": [{
                "from": [pod(sender)], "ports": port(number),
            }]})


def release_images(manifest, expected_sha):
    if not re.fullmatch(r"[0-9a-f]{40}", expected_sha):
        raise ValueError("expected a full release commit SHA")
    if (manifest.get("schema_version"), manifest.get("source_sha"), manifest.get("status")) != (
        1, expected_sha, "COMPLETE"
    ):
        raise ValueError("release manifest is incomplete or belongs to another commit")
    services = manifest.get("services", {})
    if set(services) != set(APP_SERVICES):
        raise ValueError("release manifest must contain exactly the six application services")
    images = []
    for service in APP_SERVICES:
        image = f"ghcr.io/luca5eckert/vellumhub-{service}"
        entry = services[service]
        digest = entry.get("registry_manifest_digest", "")
        if (not re.fullmatch(r"sha256:[0-9a-f]{64}", digest)
                or entry.get("image") != image or entry.get("reference") != f"{image}@{digest}"):
            raise ValueError(f"invalid release image for {service}")
        images.append({"name": image, "digest": digest})
    return images


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--auth-host", type=domain)
    parser.add_argument("--api-host", type=domain)
    parser.add_argument("--callback", type=callback_url)
    parser.add_argument("--client-id", default="vellumhub-aws-staging",
                        help="stable OAuth client ID; use a new ID for a callback migration")
    parser.add_argument("--release-manifest", type=Path)
    parser.add_argument("--release-sha")
    parser.add_argument("--ssm-parameters", action="store_true")
    args = parser.parse_args()
    if bool(args.release_manifest) != bool(args.release_sha):
        parser.error("--release-manifest and --release-sha are required together")
    if not re.fullmatch(r"[a-z0-9][a-z0-9-]{0,62}", args.client_id):
        parser.error("supply a lowercase OAuth client ID")
    if args.ssm_parameters:
        if not args.release_manifest:
            parser.error("SSM parameters require a validated release manifest")
        try:
            images = release_images(json.loads(args.release_manifest.read_text()), args.release_sha)
        except (OSError, ValueError, TypeError, AttributeError) as error:
            parser.error(str(error))
        print(json.dumps({f"{service}Digest": [image["digest"]]
                          for service, image in zip(APP_SERVICES, images, strict=True)}))
        return
    if not all((args.auth_host, args.api_host, args.callback)):
        parser.error("rendering requires --auth-host, --api-host, and --callback")
    app_origin = f"https://{urlsplit(args.callback).netloc}"
    if len({args.auth_host, args.api_host, urlsplit(args.callback).netloc}) != 3:
        parser.error("Auth, API, and the callback must use distinct hosts")

    source = Path(__file__).resolve().parents[1]
    with tempfile.TemporaryDirectory() as directory:
        root = Path(directory)
        shutil.copytree(source / "base", root / "base")
        shutil.copytree(source / "schema-registry", root / "schema-registry")
        for name in ("shared", "local", "staging"):
            shutil.copytree(source / "overlays" / name, root / "overlays" / name)
        staging = root / "overlays/staging"
        if args.release_manifest:
            try:
                images = release_images(json.loads(args.release_manifest.read_text()), args.release_sha)
            except (OSError, ValueError, TypeError, AttributeError) as error:
                parser.error(str(error))
            (staging / "kustomization.yaml").write_text(json.dumps({
                "apiVersion": "kustomize.config.k8s.io/v1beta1",
                "kind": "Kustomization",
                "namespace": "vellumhub",
                "resources": ["../local", "auth-ingress.yaml"],
                "patches": [
                    {"path": "settings.yaml"}, {"path": "gateway-ingress.yaml"},
                    # Limit access to the four clients selected by the release policies below.
                    {"target": {"kind": "NetworkPolicy", "name": "schema-registry-internal-only"},
                     "patch": '[{"op":"replace","path":"/spec/ingress","value":[]}]'},
                ],
                "images": images,
            }))
        substitutions = {
            "settings.yaml": {
                "vellumhub-spa-poc": args.client_id,
                "https://auth.vellumhub.test:8443": f"https://{args.auth_host}",
                "https://app.vellumhub.test/oauth/callback": args.callback,
                "https://app.vellumhub.test": app_origin,
            },
            "auth-ingress.yaml": {
                "auth.vellumhub.test": args.auth_host,
                "vellumhub-staging-tls": "vellumhub-aws-tls",
            },
            "gateway-ingress.yaml": {
                "api.vellumhub.test": args.api_host,
                "vellumhub-staging-tls": "vellumhub-aws-tls",
            },
        }
        for filename, replacements in substitutions.items():
            path = staging / filename
            content = path.read_text()
            for old, new in replacements.items():
                if old not in content:
                    parser.error(f"the staging template no longer contains {old} in {filename}")
                content = content.replace(old, new)
            path.write_text(content)
        result = subprocess.run(["kubectl", "kustomize", str(staging)], check=True, capture_output=True, text=True)
        if "vellumhub.test" in result.stdout or "REPLACE_WITH_" in result.stdout:
            parser.error("rendered manifests still contain staging placeholders")
        print(result.stdout, end="")
    for policy in network_policies(registry=bool(args.release_manifest)):
        print("---")
        print(json.dumps(policy))


if __name__ == "__main__":
    main()
