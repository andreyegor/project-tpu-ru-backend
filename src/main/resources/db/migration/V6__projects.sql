CREATE TABLE project_types_catalog (
    type_id SERIAL PRIMARY KEY,
    type_name VARCHAR(31) UNIQUE NOT NULL
);
INSERT INTO project_types_catalog (type_name)
VALUES ('Study'),
    ('Case'),
    ('Real');
CREATE TABLE project_statuses_catalog (
    status_id SERIAL PRIMARY KEY,
    status_name VARCHAR(31) UNIQUE NOT NULL
);
INSERT INTO project_statuses_catalog (status_name) VALUES ('Pending'), ('Approved'), ('Active'), ('Completed'), ('Rejected');

CREATE TABLE projects (
    project_id VARCHAR(8) PRIMARY KEY,
    title VARCHAR(100) NOT NULL,
    description VARCHAR(500) NOT NULL,
    type_id INT NOT NULL REFERENCES project_types_catalog (type_id) ON DELETE RESTRICT,
    status_id INT NOT NULL REFERENCES project_statuses_catalog (status_id) ON DELETE RESTRICT,
    checkpoint_id VARCHAR(16) NOT NULL REFERENCES checkpoints (checkpoints_id) ON DELETE RESTRICT,
    owner_id INT NOT NULL REFERENCES users (user_id) ON DELETE RESTRICT,
    real_partner_id VARCHAR(16) REFERENCES project_partners (partner_id) ON DELETE RESTRICT,
    user_partner_id INT REFERENCES users (user_id) ON DELETE RESTRICT,
    CHECK (
        (real_partner_id IS NOT NULL)::int + (user_partner_id IS NOT NULL)::int = 1
    ),
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    edited_at TIMESTAMP WITH TIME ZONE,
    approved_at TIMESTAMP WITH TIME ZONE
);
CREATE TABLE study_project_details (
    project_id VARCHAR(8) PRIMARY KEY REFERENCES projects (project_id) ON DELETE CASCADE,
    prerequisites VARCHAR(600) NOT NULL,
    project_goal VARCHAR(500) NOT NULL,
    key_functionality VARCHAR(300) [] NOT NULL
);
CREATE TABLE case_project_details (
    project_id VARCHAR(8) PRIMARY KEY REFERENCES projects (project_id) ON DELETE CASCADE,
    prerequisites VARCHAR(600) NOT NULL,
    project_goal VARCHAR(500) NOT NULL,
    functional VARCHAR(600) [] NOT NULL,
    problem_statement VARCHAR(1500) NOT NULL
);
CREATE TABLE real_project_details (
    project_id VARCHAR(8) PRIMARY KEY REFERENCES projects (project_id) ON DELETE CASCADE,
    product_vision VARCHAR(500) NOT NULL,
    project_goal VARCHAR(500) NOT NULL,
    business_goal VARCHAR(600) NOT NULL,
    functional VARCHAR(600) [] NOT NULL,
    non_functional VARCHAR(500) [] NOT NULL,
    business_metrics VARCHAR(200) [] NOT NULL,
    project_plan VARCHAR(400) [] NOT NULL
);
CREATE TABLE project_audiences (
    project_id VARCHAR(8) REFERENCES projects(project_id) ON DELETE CASCADE,
    segment_number INT CHECK (segment_number IN (1, 2, 3)),
    title VARCHAR(70) NOT NULL,
    min_age INT,
    max_age INT,
    description VARCHAR(200) NOT NULL,
    PRIMARY KEY (project_id, segment_number)
);
CREATE TABLE project_roles (
    role_id VARCHAR(16) PRIMARY KEY,
    project_id VARCHAR(8) NOT NULL REFERENCES projects (project_id) ON DELETE CASCADE,
    places_count INT NOT NULL,
    min_places_count INT NOT NULL,
    meta_name VARCHAR(64) NOT NULL,
    meta_description VARCHAR(512) NOT NULL
);
CREATE TABLE project_role_places (
    role_id VARCHAR(16) NOT NULL REFERENCES project_roles (role_id) ON DELETE CASCADE,
    user_id INT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, user_id)
);
CREATE TABLE project_role_skills (
    role_id VARCHAR(16) NOT NULL REFERENCES project_roles (role_id) ON DELETE CASCADE,
    skill_id VARCHAR(16) NOT NULL REFERENCES skills (skill_id) ON DELETE CASCADE,
    PRIMARY KEY (role_id, skill_id)
);