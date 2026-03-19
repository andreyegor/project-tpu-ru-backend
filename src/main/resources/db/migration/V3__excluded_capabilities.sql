ALTER TABLE users
  ADD COLUMN excluded_capabilities TEXT[] NOT NULL DEFAULT '{}'::text[];
