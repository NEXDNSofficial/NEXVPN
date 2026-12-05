# v2go collector integration (staged)

This integration is intentionally staged and manual-only. It does **not** publish third-party configurations, write them to the public repository, or expose them through the NEXVPN Worker.

## What it does

- Checks out the upstream `Danialsamadi/v2go` source at pinned revision `4ab857113b069719d853ccabac1b545e3606f059`.
- Builds the Go collector in GitHub Actions.
- Runs its built-in collection and live-connectivity checks with concurrency limited to 80.
- Uploads `working-live.txt` as a short-lived (1 day) workflow artifact for manual review.

## Run it

In GitHub, open **Actions → NEXVPN v2go collector (manual review) → Run workflow**. After a successful run, download the `nexvpn-v2go-review` artifact.

## Important limits

- A successful connectivity check only proves that a test request passed at that moment. It does not prove server operator trustworthiness, privacy, data handling, or authorization to redistribute a configuration.
- The upstream collector contains multiple third-party public sources. This workflow is manual-only and its output is not automatically imported into NEXVPN.
- Do not distribute or use an entry in a customer-facing service until its source and redistribution permission have been reviewed.
- The current NEXVPN Worker is an account/subscription API. It has no server-feed endpoint, and the repository still has no Android `VpnService` client. This workflow therefore does not create a working VPN connection.
- The upstream project is GPL-3.0-or-later. This workflow builds it as a separate tool; it does not copy its source into NEXVPN. Review the license before modifying or redistributing the collector itself.

## Next integration stage

After approved feed sources and a private storage destination are configured, add a publisher that writes only reviewed entries to private storage (for example, a Cloudflare R2 bucket). Then add a Worker endpoint that authorizes an activated device before returning the eligible feed. Never put admin tokens or storage credentials in the Android app.
