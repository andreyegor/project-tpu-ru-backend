CREATE TABLE tags
(
    tag_id   VARCHAR(16) PRIMARY KEY,
    tag_name VARCHAR(64) UNIQUE NOT NULL
);

CREATE TABLE project_tags
(
    project_id VARCHAR(8) NOT NULL REFERENCES projects (project_id) ON DELETE CASCADE,
    tag_id     VARCHAR(16) NOT NULL REFERENCES tags (tag_id) ON DELETE CASCADE,

    PRIMARY KEY (project_id, tag_id)
);