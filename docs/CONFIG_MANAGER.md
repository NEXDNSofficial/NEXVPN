# NEXVPN Config Manager

This change adds an administrator-only configuration inventory to the existing NEXVPN Worker and existing D1 database.

## What it provides

- Open `/admin/configs` on the existing Worker.
- Paste one or more supported URI configs, one per line.
- Assign each batch to account slot 1–8.
- View config metadata grouped by slot and delete entries.
- Config values are encrypted with the existing `CODE_ENCRYPTION_KEY` Worker secret before they are stored in D1. The list API never returns config values.

Supported schemes: VLESS, VMess, Trojan, Shadowsocks, Hysteria2, and TUIC.

## Deployment

1. Review and merge this branch.
2. Apply migration 0007 to the existing `nexvpn-db` database:
   `npx wrangler d1 migrations apply nexvpn-db --remote`
3. Deploy the existing Worker from this repository.
4. Ensure the existing `ADMIN_API_TOKEN` and `CODE_ENCRYPTION_KEY` Worker secrets are configured.
5. Open `https://nexvpn.alirezacxs89.workers.dev/admin/configs` and enter the admin token.

No replacement database is created. Existing subscription and account-registry tables are not modified.

## Important scope

This is the first management layer only. It stores and groups configs; it does not yet publish these records to the Android client. Client-side connection selection and health-based failover require a separate integration and testing step. It does not switch accounts to evade Cloudflare plan/request quotas. For Cloudflare Workers Free, the documented daily request limit is 100,000 requests per account; see the official [Workers limits documentation](https://developers.cloudflare.com/workers/platform/limits/).
