CREATE TABLE
    notifications (
        notification_id VARCHAR(16) PRIMARY KEY,
        notification_type VARCHAR(63) NOT NULL,
        recipient_id INT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
        created_at TIMESTAMP NOT NULL,
        viewed_at TIMESTAMP,
        deleted_at TIMESTAMP,
        is_quiet BOOLEAN NOT NULL,
        data JSONB NOT NULL
    );

CREATE INDEX notifications_recipient_created_idx ON notifications (recipient_id, created_at DESC);