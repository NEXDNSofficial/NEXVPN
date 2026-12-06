# NEXVPN Cloudflare Multi-Account Controller

## What is implemented

This branch adds a backend-only registry for up to eight Cloudflare accounts:

- D1 metadata table: `cloudflare_accounts` (migration `0006_cloudflare_account_registry.sql`).
- Admin UI: `/admin/cloudflare`.
- Admin APIs:
  - `GET /admin/cloudflare/accounts`
  - `POST /admin/cloudflare/accounts` (register/update a slot)
  - `POST /admin/cloudflare/accounts/enabled` (enable/disable a slot)
  - `POST /admin/cloudflare/accounts/check` (check that each configured token can read its matching account)
  - `POST /admin/cloudflare/usage` (refresh today's account-wide Workers request estimate through GraphQL Analytics)
- API tokens are Worker secrets, never D1 rows, Git files, or Android app data.
- The check endpoint returns only status/error codes. It never returns token values.

## Important architecture limitation

A Cloudflare API token is an authorization credential; it is not compute capacity and does not make an invocation of the existing Worker run under another account. The current NEXVPN Worker invocation is still billed and limited under the Cloudflare account where that Worker is deployed. Calling another account's API with a token does not transfer that invocation or its quota.

This branch therefore implements secure account registration and access-health checks. It does **not** rotate a running Worker invocation to another account, combine Free quotas, or bypass a daily limit. A separate, provider-approved deployment and routing topology would be required for independent Worker services, and must be designed within Cloudflare's written approval and product limits. Cloudflare accounts are also not VPS instances and do not provide WireGuard exit IPs.

## Deploying the D1 schema

Review the migration, then apply it to the existing database only when ready:

```bash
npx wrangler d1 migrations apply nexvpn-db --remote
```

Do not create a replacement database. The existing `wrangler.toml` already contains the current D1 database binding and ID.

## Registering API tokens as Worker secrets

After deploying the Worker code, add each token separately. Run these commands in the repository directory and enter the token only at the secure prompt:

```bash
npx wrangler secret put CF_ACCOUNT_1_API_TOKEN
npx wrangler secret put CF_ACCOUNT_2_API_TOKEN
npx wrangler secret put CF_ACCOUNT_3_API_TOKEN
npx wrangler secret put CF_ACCOUNT_4_API_TOKEN
npx wrangler secret put CF_ACCOUNT_5_API_TOKEN
npx wrangler secret put CF_ACCOUNT_6_API_TOKEN
npx wrangler secret put CF_ACCOUNT_7_API_TOKEN
npx wrangler secret put CF_ACCOUNT_8_API_TOKEN
```

Use a separate, least-privilege token for each account. Each token needs both `Account Settings: Read` (for the account health check) and `Account Analytics: Read` (for the daily Workers usage estimate). Do not paste token values into the admin form, GitHub, source files, Android Studio, or chat. The token is stored as a Worker secret for the NEXVPN Worker environment.

## Registering account metadata

Open `/admin/cloudflare` on the deployed NEXVPN Worker. Enter the existing `ADMIN_API_TOKEN` in the page, then register each slot with:
- Slot number (1–8)
- Cloudflare Account ID (32-character account ID)
- Display name

After adding the corresponding Worker secret, use **Check tokens and account access**. A healthy result confirms the token can read the registered account. Use **Refresh daily usage** to query Workers Analytics for all Workers in that account and display an estimate of today's requests against 100,000.

## What this does not do

- It does not create VPN exit servers or WireGuard peers.
- It does not turn Cloudflare Workers into VPS machines.
- It does not automatically transfer client traffic to another account when the current Worker reaches a plan limit.
- It does not deploy to Cloudflare or apply the migration automatically.
- The daily usage display is an Analytics estimate, not Cloudflare's authoritative billing/quota counter. Analytics can lag and may differ from billable usage; use the Cloudflare dashboard as the source of truth. The display is refreshed on demand, not continuously.

## Deployment sequence

1. Review and merge this branch only after the Worker code and migration have passed CI.
2. Apply migration 0006 to the existing D1 database.
3. Deploy the Worker from the authorized Cloudflare account.
4. Add the eight secrets with Wrangler.
5. Register the account IDs in `/admin/cloudflare` and run the access checks.
6. Confirm the intended architecture with Cloudflare before building any multi-deployment traffic routing.
