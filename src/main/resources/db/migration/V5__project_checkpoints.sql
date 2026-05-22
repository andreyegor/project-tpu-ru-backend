CREATE TABLE checkpoints
(
    checkpoints_id VARCHAR(16) PRIMARY KEY,
    name           VARCHAR(255) NOT NULL
);

CREATE TABLE checkpoint_items
(
    id              SERIAL PRIMARY KEY,
    checkpoints_id  VARCHAR(16)  NOT NULL REFERENCES checkpoints (checkpoints_id) ON DELETE CASCADE,
    title           VARCHAR(255) NOT NULL,
    deadline        DATE         NOT NULL,
    UNIQUE (checkpoints_id, title)
);

CREATE INDEX idx_checkpoint_items_checkpoints_id ON checkpoint_items (checkpoints_id);
CREATE INDEX idx_checkpoint_items_deadline ON checkpoint_items (deadline);
