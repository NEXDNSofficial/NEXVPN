#!/usr/bin/env python3
"""Convert v2go's live-tested, country-split configs into NEXVPN Worker feed."""
import argparse
import base64
import hashlib
import json
import os
import socket
import time
import urllib.error
import urllib.request
from pathlib import Path
from urllib.parse import urlsplit

WORKER_COUNTRIES = {"FR", "NZ", "US", "GB", "IT", "DE", "NL", "JP", "CA", "SG"}
WORKER_PROTOCOLS = {"vless", "vmess", "trojan", "ss", "hy2", "tuic"}
V2GO_REVISION = "4ab857113b069719d853ccabac1b545e3606f059"
SOURCE_URL = f"https://github.com/Danialsamadi/v2go/tree/{V2GO_REVISION}"


def endpoint(config: str, protocol: str):
    if protocol == "vmess":
        payload = config[len("vmess://"):].split("#", 1)[0]
        payload += "=" * (-len(payload) % 4)
        data = json.loads(base64.urlsafe_b64decode(payload).decode("utf-8"))
        return str(data["add"]), int(data["port"])
    parsed = urlsplit(config)
    if not parsed.hostname or parsed.port is None:
        raise ValueError("missing endpoint")
    return parsed.hostname, parsed.port


def tcp_latency(host: str, port: int):
    started = time.monotonic()
    with socket.create_connection((host, port), timeout=3):
        return max(1, int((time.monotonic() - started) * 1000))


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("--country-dir", required=True)
    args = parser.parse_args()

    worker_url = os.environ.get("NEXVPN_WORKER_URL", "").rstrip("/")
    token = os.environ.get("NEXVPN_WORKER_ADMIN_TOKEN", "")
    permission_confirmed = os.environ.get("NEXVPN_FEED_PERMISSION_CONFIRMED", "").strip().lower() == "true"
    if not worker_url.startswith("https://"):
        raise SystemExit("NEXVPN_WORKER_URL must be an HTTPS URL.")
    if not token:
        raise SystemExit("Missing GitHub secret NEXVPN_WORKER_ADMIN_TOKEN.")
    if not permission_confirmed:
        raise SystemExit("Publishing blocked: set repository variable NEXVPN_FEED_PERMISSION_CONFIRMED=true only after confirming you have permission to redistribute the collected configurations.")

    country_dir = Path(args.country_dir)
    servers, seen = [], set()
    for path in sorted(country_dir.glob("*.txt")):
        country = path.stem.upper()
        if country not in WORKER_COUNTRIES:
            continue
        for raw in path.read_text(encoding="utf-8", errors="replace").splitlines():
            config = raw.strip()
            if not config or config.startswith("#"):
                continue
            protocol = config.split("://", 1)[0].lower() if "://" in config else ""
            if protocol not in WORKER_PROTOCOLS or len(config) > 12000:
                continue
            digest = hashlib.sha256(config.encode()).hexdigest()
            if digest in seen:
                continue
            try:
                host, port = endpoint(config, protocol)
                latency = tcp_latency(host, port)
            except Exception:
                continue
            seen.add(digest)
            servers.append({
                "id": digest[:32],
                "country": country,
                "protocol": protocol,
                "config": config,
                "source": SOURCE_URL,
                "permissionConfirmed": True,
                "checkedAt": int(time.time() * 1000),
                "latencyMs": latency,
            })

    servers.sort(key=lambda item: item["latencyMs"])
    servers = servers[:500]
    if not servers:
        raise SystemExit("No supported, reachable servers found; refusing to publish an empty feed.")

    payload = json.dumps({"version": 1, "servers": servers}, separators=(",", ":")).encode()
    request = urllib.request.Request(
        worker_url + "/admin/feed/publish",
        data=payload,
        headers={
            "Authorization": "Bearer " + token,
            "Content-Type": "application/json",
            "User-Agent": "NEXVPN-FeedPublisher/1.0 (+https://github.com/NEXDNSofficial/NEXVPN)",
        },
        method="POST",
    )
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            result = json.loads(response.read().decode())
    except urllib.error.HTTPError as exc:
        detail = exc.read().decode(errors="replace")[:500]
        raise SystemExit(f"Worker rejected feed (HTTP {exc.code}): {detail}")
    if not result.get("ok") or result.get("count") != len(servers):
        raise SystemExit("Worker did not confirm the full feed publication.")
    print(f"Published {len(servers)} verified configs to NEXVPN Worker.")
    status_request = urllib.request.Request(
        worker_url + "/admin/feed/status",
        headers={
            "Authorization": "Bearer " + token,
            "User-Agent": "NEXVPN-FeedPublisher/1.0 (+https://github.com/NEXDNSofficial/NEXVPN)",
        },
    )
    with urllib.request.urlopen(status_request, timeout=20) as response:
        status = json.loads(response.read().decode())
    if not status.get("ok") or not status.get("ready") or status.get("count") != len(servers):
        raise SystemExit("Feed status check failed after publication.")
    print(f"Worker status confirmed: ready={status['ready']}, count={status['count']}.")


if __name__ == "__main__":
    main()
