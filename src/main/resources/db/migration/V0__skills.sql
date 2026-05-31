CREATE TABLE skills(
    skill_id varchar(16) PRIMARY KEY,
    skill_name varchar(127) NOT NULL
);
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE INDEX IF NOT EXISTS skills_search_trgm_idx ON skills USING GIN (
    lower(skill_id || ' ' ||skill_name) gin_trgm_ops
);