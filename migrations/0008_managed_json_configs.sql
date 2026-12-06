-- Store imported JSON configuration documents separately from URI-line configs.
CREATE TABLE IF NOT EXISTS managed_json_configs (
  id TEXT PRIMARY KEY,
  account_slot INTEGER NOT NULL CHECK (account_slot BETWEEN 1 AND 8),
  label TEXT NOT NULL,
  config TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0,1)),
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_managed_json_configs_account_enabled
  ON managed_json_configs(account_slot, enabled, created_at);
