# NEXVPN Cloudflare Multi-Account Controller

## Scope

This is a backend-only account registry foundation for up to eight Cloudflare accounts.
The Android application must never receive Cloudflare API tokens or account-management
credentials. Account IDs and operational status belong in D1; API tokens belong only
in Worker secrets.

**Important:** a Cloudflare account is not a VPN exit server and does not provide a
WireGuard tunnel or a public IP in a chosen country. This controller manages Cloudflare
resources and account health only.

## Current implementation status

- D1 registry schema: `migrations/0006_cloudflare_account_registry.sql`.
- Maximum eight slots, unique Cloudflare account IDs.
- Stores enabled/disabled state, health, observed usage, configured daily limit,
  reset timestamp, and last error metadata.
- No API tokens are stored in D1 or committed to Git.
- This migration is not applied to the live D1 database.

## Credentials

When account monitoring is implemented, use separate Worker secrets for each slot,
for example `CF_ACCOUNT_1_API_TOKEN` through `CF_ACCOUNT_8_API_TOKEN`.
Each token should be scoped to the minimum required read permissions for its own
account. Do not put token values in `wrangler.toml`, source files, Android resources,
GitHub commits, issues, or chat messages.

The secret names above are a proposed binding convention; they are not configured
until explicitly added to the deployed Worker environment.

## Traffic routing and quota handling

Do not assume that storing eight tokens makes one Worker execute under eight accounts.
A Worker invocation is billed/limited to the account in which that Worker deployment
runs. Calling another account's Cloudflare API with its token does not transfer the
current request to that account.

Before implementing any cross-account traffic routing, document the provider-approved
architecture and verify how the client reaches the separate deployments. The controller
must not silently retry quota-exhausted requests against another free account unless
the exact routing model and aggregation have been explicitly authorized by Cloudflare.
For operational outages, ordinary health-based failover between independently deployed,
authorized services can be implemented separately.

## Next implementation steps

1. Add admin-only endpoints to register, disable, and inspect account slots.
2. Add read-only Cloudflare API health/usage polling using the per-slot secrets.
3. Add tests for secret isolation, slot validation, stale usage data, and account health.
4. Only then design routing against the exact supported Worker deployments.
5. Apply D1 migration and deploy only after reviewing the diff and confirming authorization.

No live Cloudflare resources are changed by this branch.
