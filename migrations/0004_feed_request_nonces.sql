-- One-time nonce storage for signed server-feed requests.
CREATE TABLE IF NOT EXISTS feed_request_nonces (
  nonce TEXT PRIMARY KEY,
  code_hash TEXT NOT NULL,
  created_at INTEGER NOT NULL,
  expires_at INTEGER NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_feed_request_nonces_expiry ON feed_request_nonces(expires_at);
