# NEXVPN private server-feed API

The approved server feed is stored in Cloudflare D1. No R2 bucket, R2 subscription, or external object-storage binding is required.

## Cloudflare setup

1. Apply migrations in order: `0004_feed_request_nonces.sql`, `0005_d1_server_feed.sql`, then `0006_add_3g_free_plan.sql`.
2. Keep `ADMIN_API_TOKEN` and `CODE_ENCRYPTION_KEY` as Worker secrets only.
3. Deploy the Worker after the migrations are applied.

The existing D1 binding remains `DB`. There is no `FEED_BUCKET` binding.

## Endpoints

- `POST /admin/feed/publish` — admin-only; validates and replaces the D1 server feed.
- `GET /admin/feed/status` — admin-only; reports feed readiness and record count.
- `POST /api/servers` — returns only fresh servers in the activated subscription's country allowance, after device-signature verification.

The Worker enforces the plan country allowlist server-side, so a client cannot request a country outside its subscription. The client signs this exact UTF-8 message using the non-exportable P-256 key already bound during activation:

```text
NEXVPN|servers|<UPPERCASE_CODE>|<TIMESTAMP_MS>|<32_TO_64_HEX_NONCE>
```

Request JSON:

```json
{
  "code": "NEX-...",
  "timestamp": 1790000000000,
  "nonce": "32_or_more_hex_characters",
  "signature": "BASE64_SIGNATURE"
}
```

The timestamp must be within 60 seconds. The nonce is single-use and stored in D1 to block replay. The device key is read from the subscription record; the caller cannot supply a replacement public key.

## Feed publishing

Publish JSON with this structure. The timestamp fields are Unix milliseconds.

```json
{
  "version": 1,
  "servers": [
    {
      "id": "fr-vless-01",
      "country": "FR",
      "protocol": "vless",
      "config": "vless://REDACTED",
      "source": "https://raw.githubusercontent.com/OWNER/REPO/BRANCH/FILE",
      "permissionConfirmed": true,
      "checkedAt": 1790000000000,
      "latencyMs": 240
    }
  ]
}
```

Only HTTPS source URLs, supported protocol URI prefixes, known country codes, unique IDs, and recently checked entries are accepted. A maximum of 500 records is accepted per publish. Each record is stored separately in D1; the publish operation replaces the previous feed atomically through a D1 batch.

The publisher requires `permissionConfirmed: true`; this is an operator attestation, not an automated legal verification. Do not publish a configuration unless the source owner has explicitly allowed this use and redistribution.

The publisher accepts only recently live-checked entries (30 minutes). The API keeps a published feed available for up to 90 minutes, which supports the hourly collector and one missed-run grace window. It filters countries according to the active subscription plan: 3G = FR/NZ; 4G = FR/NZ/US/GB/IT; 5G = all ten catalog countries. It returns raw configuration links only to a currently activated, unexpired, non-revoked subscription bound to the signing device.

## v2go workflow

The Actions workflow runs the built-in source list maintained by upstream v2go (at a pinned revision), live-tests candidates, and publishes the resulting country-split feed to the Worker. It is scheduled hourly (`0 * * * *`) and can also be started manually. The collector currently uses upstream country-split filenames as the country label; this is not an independent geolocation check of the proxy exit IP. Public aggregation and a successful TCP reachability test do not establish that a source permits redistribution, that the proxy is trustworthy, or that its exit location matches its label. Only use sources for which redistribution and use are explicitly authorized.

## Remaining work before a real connection

- Apply migrations 0004, 0005, and 0006, then deploy the Worker.
- Review source provenance and permission before preparing a manifest.
- Publish an approved manifest through the admin endpoint.
- Implement and test the Android VpnService + Xray-compatible core, including device signing and feed parsing.
- Add server-side gateway/session controls and verify that each advertised country has an actual authorized gateway.

This API does not itself provide a VPN tunnel. A healthy proxy test is not proof of privacy or trustworthiness.
