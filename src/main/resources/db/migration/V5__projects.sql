-- 1. Каталоги типов и статусов
CREATE TABLE project_types_catalog
(
    type_id   SERIAL PRIMARY KEY,
    type_name VARCHAR(31) UNIQUE NOT NULL
);
INSERT INTO project_types_catalog (type_name) VALUES ('Study'), ('Case'), ('Real');

CREATE TABLE project_statuses_catalog
(
    status_id   SERIAL PRIMARY KEY,
    status_name VARCHAR(31) UNIQUE NOT NULL
);
INSERT INTO project_statuses_catalog (status_name) VALUES ('Pending'), ('Active'), ('Completed'), ('Archived');

CREATE TABLE checkpoints_catalog
(
    checkpoint_id VARCHAR(8) PRIMARY KEY,
    name          VARCHAR(255) UNIQUE NOT NULL
);

CREATE TABLE projects
(
    project_id      VARCHAR(8) PRIMARY KEY,

    type_id         INT                      NOT NULL REFERENCES project_types_catalog (type_id) ON DELETE RESTRICT,
    status_id       INT                      NOT NULL REFERENCES project_statuses_catalog (status_id) ON DELETE RESTRICT,
    checkpoint_id   VARCHAR(8)               NOT NULL REFERENCES checkpoints_catalog (checkpoint_id) ON DELETE RESTRICT,

    owner_id        INT                      NOT NULL REFERENCES users (user_id) ON DELETE RESTRICT,

    real_partner_id VARCHAR(16) REFERENCES project_partners (partner_id) ON DELETE RESTRICT,
    user_partner_id INT REFERENCES users (user_id) ON DELETE RESTRICT,
    CHECK (
        (real_partner_id IS NOT NULL)::int +
        (user_partner_id IS NOT NULL)::int = 1
        ),

    created_at      TIMESTAMP WITH TIME ZONE NOT NULL,
    edited_at       TIMESTAMP WITH TIME ZONE,
    approved_at     TIMESTAMP WITH TIME ZONE
);

CREATE TABLE study_project_details
(
    project_id  VARCHAR(8) PRIMARY KEY REFERENCES projects (project_id) ON DELETE CASCADE,
    title       VARCHAR(64)    NOT NULL,
    description VARCHAR(512)   NOT NULL,
    problem     VARCHAR(500)   NOT NULL,
    goal        VARCHAR(500)   NOT NULL,
    mvp         VARCHAR(100)[] NOT NULL
);

CREATE TABLE case_project_details
(
    project_id   VARCHAR(8) PRIMARY KEY REFERENCES projects (project_id) ON DELETE CASCADE,
    title        VARCHAR(64)    NOT NULL,
    description  VARCHAR(512)   NOT NULL,
    problem      VARCHAR(800)   NOT NULL,
    context      VARCHAR(1200)  NOT NULL,
    audience     VARCHAR(300)   NOT NULL,
    requirements VARCHAR(150)[] NOT NULL,
    mvp          VARCHAR(100)[] NOT NULL
);

CREATE TABLE real_project_details
(
    project_id     VARCHAR(8) PRIMARY KEY REFERENCES projects (project_id) ON DELETE CASCADE,
    title          VARCHAR(64)    NOT NULL,
    description    VARCHAR(512)   NOT NULL,
    product_vision VARCHAR(1100)  NOT NULL,
    project_goal   VARCHAR(400)   NOT NULL,
    business_goal  VARCHAR(400)   NOT NULL,
    audience       VARCHAR(1500)  NOT NULL,
    requirements   VARCHAR(150)[] NOT NULL,
    metrics        VARCHAR(80)[] NOT NULL
);

CREATE TABLE project_roles
(
    role_id          VARCHAR(16) PRIMARY KEY,
    project_id       VARCHAR(8)   NOT NULL REFERENCES projects (project_id) ON DELETE CASCADE,
    places_count     INT          NOT NULL,
    min_places_count INT          NOT NULL,
    meta_name        VARCHAR(64)  NOT NULL,
    meta_description VARCHAR(512) NOT NULL
);

CREATE TABLE project_role_places
(
    role_id VARCHAR(16) NOT NULL REFERENCES project_roles (role_id) ON DELETE CASCADE,
    user_id INT         NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, user_id)
);
CREATE TABLE project_role_skills
(
    role_id   VARCHAR(16) NOT NULL REFERENCES project_roles (role_id) ON DELETE CASCADE,
    skill_id  VARCHAR(16) NOT NULL REFERENCES skills (skill_id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, skill_id)
);