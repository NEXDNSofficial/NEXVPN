-- NEXVPN subscription and device-binding schema
PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS subscriptions (
  code_hash TEXT PRIMARY KEY,
  plan TEXT NOT NULL CHECK (plan IN ('NEX_4G_PREMIUM', 'NEX_5G_ULTIMATE')),
  duration_months INTEGER NOT NULL CHECK (duration_months IN (1, 3, 6, 12)),
  created_at INTEGER NOT NULL,
  activated_at INTEGER,
  expires_at INTEGER,
  device_public_key_hash TEXT,
  device_public_key_jwk TEXT,
  revoked_at INTEGER,
  CHECK (
    (activated_at IS NULL AND expires_at IS NULL) OR
    (activated_at IS NOT NULL AND expires_at IS NOT NULL)
  )
);

CREATE TABLE IF NOT EXISTS device_challenges (
  id TEXT PRIMARY KEY,
  purpose TEXT NOT NULL CHECK (purpose IN ('activate', 'logout')),
  nonce TEXT NOT NULL,
  public_key_hash TEXT NOT NULL,
  public_key_jwk TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL,
  used_at INTEGER
);

CREATE INDEX IF NOT EXISTS idx_subscriptions_expiry ON subscriptions(expires_at);
CREATE INDEX IF NOT EXISTS idx_challenges_expiry ON device_challenges(expires_at);
