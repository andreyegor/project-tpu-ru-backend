CREATE TABLE oauth_sessions(
    session_id UUID PRIMARY KEY,
    user_id INT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    encrypted_token TEXT NOT NULL,
    issued_at TIMESTAMP NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    is_revoked BOOLEAN NOT NULL DEFAULT FALSE
);
CREATE EXTENSION IF NOT EXISTS pg_cron;
SELECT cron.schedule(
    'cleanup_oauth_sessions',
    '0 3 * * *',
    $$
    DELETE FROM oauth_sessions
    WHERE (
        is_revoked = TRUE
        AND expires_at < NOW() - INTERVAL '7 days'
      )
      OR (
        is_revoked = FALSE
        AND expires_at < NOW() - INTERVAL '14 days'
      );
    $$
);