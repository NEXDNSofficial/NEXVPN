# NEXVPN private server-feed API

This is the server-feed layer for the Android client. It is deliberately separate from the subscription-code API and uses a private Cloudflare R2 bucket.

## Cloudflare setup still required

1. Create an R2 bucket named `nexvpn-feed` in the same Cloudflare account as the Worker.
2. Keep the bucket private; do not enable public access or publish its object URL.
3. Deploy the Worker with the `FEED_BUCKET` binding in `wrangler.toml`.
4. Apply migration `0004_feed_request_nonces.sql` to D1.
5. Keep `ADMIN_API_TOKEN` and `CODE_ENCRYPTION_KEY` as Worker secrets only.

The repository change does not create the R2 bucket or deploy the Worker. Do not paste secret values into GitHub, chat, or the Android project.

## Endpoints

- `POST /admin/feed/publish` — admin-only; validates and replaces the private manifest.
- `GET /admin/feed/status` — admin-only; reports whether a manifest exists.
- `POST /api/servers` — returns only fresh servers in the activated subscription's country allowance, after device-signature verification.

The client signs this exact UTF-8 message using the non-exportable P-256 key already bound during activation:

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

## Manifest format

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

Only HTTPS raw source URLs, supported protocol URI prefixes, known country codes, unique IDs, and recently checked entries are accepted. The publisher requires `permissionConfirmed: true`; this is an operator attestation, not an automated legal verification. Do not publish a configuration unless the source owner has explicitly allowed this use and redistribution.

The API rejects manifests older than 30 minutes and filters countries according to the active paid plan. It returns raw configuration links only to a currently activated, unexpired, non-revoked subscription bound to the signing device.

## v2go workflow

The Actions workflow runs the built-in source list maintained by upstream v2go (at a pinned revision) and live-tests candidates. It is configured to run every eight hours (`0 */8 * * *`) and can also be started manually. GitHub scheduled workflows run from the repository's default branch, so this cadence starts only after the workflow change is merged into `main` and Actions is enabled. The resulting `working-live.txt` is a one-day review artifact; it is refreshed on each successful run but is not automatically published to NEXVPN users. Public aggregation does not establish that each source permits redistribution or that its operators are trustworthy. Review source provenance and permission before preparing a manifest.

## Remaining work before a real connection

- Merge the workflow change into the default branch to enable scheduled runs.
- Create and bind the R2 bucket, apply migration 0004, and deploy the Worker.
- Provide a source URL or file whose owner has authorized use and redistribution.
- Review the manifest and publish it through the admin endpoint.
- Implement and test the Android VpnService + Xray-compatible core, including device signing and feed parsing.
- Add server-side gateway/session controls and verify that each advertised country has an actual authorized gateway.

This API does not itself provide a VPN tunnel. A healthy proxy test is not proof of privacy or trustworthiness.
