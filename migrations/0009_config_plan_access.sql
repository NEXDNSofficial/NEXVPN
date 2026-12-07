-- Associate each managed JSON config with the minimum subscription tier allowed to receive it.
ALTER TABLE managed_json_configs
  ADD COLUMN minimum_plan TEXT NOT NULL DEFAULT 'NEX_4G_PREMIUM'
  CHECK (minimum_plan IN ('NEX_4G_PREMIUM', 'NEX_5G_ULTIMATE'));

CREATE INDEX IF NOT EXISTS idx_managed_json_configs_plan_enabled
  ON managed_json_configs(minimum_plan, enabled, created_at);
