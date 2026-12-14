-- IF NOT EXISTS supports databases that already applied the former manual script.
CREATE TABLE IF NOT EXISTS access_tokens (
    token_hash VARCHAR(64) PRIMARY KEY,
    user_id UUID NOT NULL,
    credential_fingerprint VARCHAR(64) NOT NULL,
    expires_at TIMESTAMP(6) WITH TIME ZONE NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_access_tokens_expiry ON access_tokens (expires_at);
