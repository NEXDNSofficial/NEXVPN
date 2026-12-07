-- Extend the subscription plan constraint for the free speed tier.
-- Preserve every existing subscription field and remove the obsolete per-plan JSON gate.

DROP INDEX IF EXISTS idx_managed_json_configs_plan_enabled;
ALTER TABLE managed_json_configs DROP COLUMN minimum_plan;

CREATE TABLE subscriptions_new (
  code_hash TEXT PRIMARY KEY,
  plan TEXT NOT NULL CHECK (plan IN ('NEX_3G_FREE', 'NEX_4G_PREMIUM', 'NEX_5G_ULTIMATE')),
  duration_months INTEGER NOT NULL CHECK (duration_months IN (1, 3, 6, 12)),
  created_at INTEGER NOT NULL,
  activated_at INTEGER,
  expires_at INTEGER,
  device_public_key_hash TEXT,
  device_public_key_jwk TEXT,
  revoked_at INTEGER,
  code_ciphertext TEXT,
  bonus_months INTEGER NOT NULL DEFAULT 0,
  CHECK (
    (activated_at IS NULL AND expires_at IS NULL) OR
    (activated_at IS NOT NULL AND expires_at IS NOT NULL)
  )
);

INSERT INTO subscriptions_new (
  code_hash, plan, duration_months, created_at, activated_at, expires_at,
  device_public_key_hash, device_public_key_jwk, revoked_at, code_ciphertext, bonus_months
)
SELECT
  code_hash, plan, duration_months, created_at, activated_at, expires_at,
  device_public_key_hash, device_public_key_jwk, revoked_at, code_ciphertext, bonus_months
FROM subscriptions;

DROP TABLE subscriptions;
ALTER TABLE subscriptions_new RENAME TO subscriptions;
CREATE INDEX IF NOT EXISTS idx_subscriptions_expiry ON subscriptions(expires_at);
