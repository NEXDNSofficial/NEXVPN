-- D1-backed approved server feed (replaces the optional R2 bucket).
CREATE TABLE IF NOT EXISTS feed_servers (
  id TEXT PRIMARY KEY,
  country TEXT NOT NULL,
  protocol TEXT NOT NULL,
  config TEXT NOT NULL,
  source TEXT NOT NULL,
  permission_confirmed INTEGER NOT NULL CHECK (permission_confirmed IN (0, 1)),
  checked_at INTEGER NOT NULL,
  latency_ms INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_feed_servers_country_checked
  ON feed_servers(country, checked_at);
CREATE INDEX IF NOT EXISTS idx_feed_servers_checked_latency
  ON feed_servers(checked_at, latency_ms);

CREATE TABLE IF NOT EXISTS feed_metadata (
  id INTEGER PRIMARY KEY CHECK (id = 1),
  generated_at INTEGER NOT NULL,
  server_count INTEGER NOT NULL
);
