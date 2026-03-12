CREATE TABLE sessions (
  session_id UUID PRIMARY KEY,
  user_id INT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
  token_hash TEXT NOT NULL,
  issued_at TIMESTAMP NOT NULL,
  expires_at TIMESTAMP NOT NULL,
  is_revoked BOOLEAN NOT NULL DEFAULT FALSE
);
-- Недоступен в render.com, раскомментировать на проде
SELECT cron.schedule(
    'cleanup_sessions',
    '0 3 * * *',
    $$
    DELETE FROM sessions
    WHERE (
        is_revoked = TRUE
        AND expires_at < NOW() - INTERVAL '15 days'
      )
      OR (
        is_revoked = FALSE
        AND expires_at < NOW() - INTERVAL '30 days'
      );
    $$
);