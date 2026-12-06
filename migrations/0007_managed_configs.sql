-- Admin-managed VLESS/VMess/Trojan/Shadowsocks/Hysteria2/TUIC configs grouped by account slot.
CREATE TABLE IF NOT EXISTS managed_configs (
  id TEXT PRIMARY KEY,
  account_slot INTEGER NOT NULL CHECK (account_slot BETWEEN 1 AND 8),
  label TEXT NOT NULL,
  protocol TEXT NOT NULL CHECK (protocol IN ('vless','vmess','trojan','ss','hy2','tuic')),
  config TEXT NOT NULL,
  enabled INTEGER NOT NULL DEFAULT 1 CHECK (enabled IN (0,1)),
  created_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_managed_configs_account_enabled
  ON managed_configs(account_slot, enabled, created_at);
