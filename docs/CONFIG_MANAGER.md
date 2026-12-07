# NEXVPN Config Manager

This change adds an administrator-only configuration inventory to the existing NEXVPN Worker and existing D1 database.

## What it provides

- Open `/admin/configs` on the existing Worker.
- Paste one or more supported URI configs, one per line.
- Assign each batch to account slot 1–8.
- View config metadata grouped by slot and delete entries.
- Config values are encrypted with the existing `CODE_ENCRYPTION_KEY` Worker secret before they are stored in D1. The list API never returns config values.
- JSON documents are also encrypted with `CODE_ENCRYPTION_KEY` in the existing D1 database. The admin list endpoint returns metadata only.
- The Android runtime can request enabled JSON documents from `POST /api/configs`. The request must contain `code`, a fresh 32–64 character hex `nonce`, a millisecond `timestamp`, and a P-256 ECDSA signature made by the device key already bound to that subscription.
- The signature message is exactly `NEXVPN|configs|{UPPERCASE_CODE}|{timestamp}|{nonce}`. This endpoint rejects expired/unbound/revoked subscriptions, timestamps outside 60 seconds, invalid signatures, and reused nonces.
- Successful responses contain `{ ok, count, items }`; each item contains `id`, `accountSlot`, `label`, `createdAt`, and the decrypted JSON object in `config`. Responses are private and non-cacheable. Up to 20 enabled documents and 2 MiB total decoded JSON are returned per request.
- The endpoint exposes configuration secrets only to the currently bound, authenticated device over HTTPS. Never log response bodies or place returned JSON in analytics/crash reports.

Supported schemes: VLESS, VMess, Trojan, Shadowsocks, Hysteria2, and TUIC.

## Deployment

1. Review and merge this branch.
2. Apply all pending migrations to the existing `nexvpn-db` database, in order (including 0009 and 0010):
   `npx wrangler d1 migrations apply nexvpn-db --remote`
3. Deploy the existing Worker from this repository.
4. Ensure the existing `ADMIN_API_TOKEN` and `CODE_ENCRYPTION_KEY` Worker secrets are configured.
5. Open `https://nexvpn.alirezacxs89.workers.dev/admin/configs` and enter the admin token.

No replacement database is created. Existing subscription and account-registry tables are not modified.

## Important scope

This management layer publishes enabled JSON records to the authenticated Android device through `POST /api/configs`. All subscription plans receive the same enabled JSON configuration set. The admin panel does not assign a minimum plan to a configuration. Plan differences are expressed only through the speed policy. This does not switch accounts to evade Cloudflare plan/request quotas. For Cloudflare Workers Free, the documented daily request limit is 100,000 requests per account; see the official [Workers limits documentation](https://developers.cloudflare.com/workers/platform/limits/).


## Android request example

The app must sign the exact message above with its locally-held P-256 private key and send:

```json
{
  "code": "NEX-REDACTED",
  "nonce": "32-or-more-hex-characters",
  "timestamp": 0,
  "signature": "BASE64_ECDSA_SIGNATURE"
}
```

Use the current Unix time in milliseconds for `timestamp`. Do not ship a shared admin token in the APK. This endpoint does not yet select a protocol engine or establish a tunnel; those are later integration stages.


## Subscription speed policy

- `NEX_3G_FREE`: API policy is capped at 850 KiB/s (`870400` bytes/second).
- `NEX_4G_PREMIUM`: API policy is capped at 2 MiB/s (`2097152` bytes/second).
- `NEX_5G_ULTIMATE`: API policy is uncapped (`limitBps: null`); actual speed depends on the user's internet connection and available server capacity.
- The same policy is returned by activation and `POST /api/configs`.
- This is policy metadata, not a server-side traffic shaper. The Android tunnel engine must enforce the cap in a later client integration stage; until then, no real throughput cap is guaranteed.
- The schema now recognizes `NEX_3G_FREE`, but anonymous/no-code free enrollment is a separate entitlement flow and is not created by the paid activation-code generator. The Android client must also enforce the returned cap; the Worker metadata alone does not shape traffic.

## Database migration

Apply migration 0009 to the existing D1 database after 0008:

`npx wrangler d1 migrations apply nexvpn-db --remote`
