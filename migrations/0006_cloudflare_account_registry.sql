-- Cloudflare account registry for the NEXVPN backend controller.
-- This stores account metadata only. Never store API tokens in D1.
CREATE TABLE IF NOT EXISTS cloudflare_accounts (
  slot INTEGER PRIMARY KEY CHECK (slot BETWEEN 1 AND 8),
  account_id TEXT NOT NULL UNIQUE,
  display_name TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0, 1)),
  health_status TEXT NOT NULL DEFAULT 'unknown'
    CHECK (health_status IN ('unknown', 'healthy', 'degraded', 'unavailable', 'disabled')),
  daily_request_count INTEGER NOT NULL DEFAULT 0 CHECK (daily_request_count >= 0),
  daily_request_limit INTEGER NOT NULL DEFAULT 100000 CHECK (daily_request_limit > 0),
  usage_reset_at INTEGER,
  last_checked_at INTEGER,
  last_error_code TEXT,
  last_error_at INTEGER,
  created_at INTEGER NOT NULL,
  updated_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_cloudflare_accounts_enabled_health
  ON cloudflare_accounts(enabled, health_status, slot);
