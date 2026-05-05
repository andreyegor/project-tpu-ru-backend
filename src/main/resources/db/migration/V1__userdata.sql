CREATE TABLE users(
    user_id INT PRIMARY KEY,
    email varchar(255) NOT NULL,
    profile_picture VARCHAR(2047),
    first_name varchar(255) NOT NULL,
    last_name varchar(255) NOT NULL,
    bio varchar(511) NOT NULL,
    skills varchar(255) NOT NULL,
    experience varchar(255) NOT NULL,
    excluded_capabilities TEXT [] NOT NULL DEFAULT '{}'::text []
);
CREATE TABLE courses_catalog(
    course_id SERIAL PRIMARY KEY,
    course_name varchar(31) UNIQUE NOT NULL
);
INSERT INTO courses_catalog (course_name)
VALUES ('1'),
    ('2'),
    ('3'),
    ('4'),
    ('5'),
    ('6'),
    ('1 магистратура'),
    ('2 магистратура');
CREATE TABLE schools_catalog(
    school_id SERIAL PRIMARY KEY,
    school_name varchar(50) UNIQUE NOT NULL
);
INSERT INTO schools_catalog (school_name)
VALUES ('ИШПР'),
    ('ИШЭ'),
    ('ИЯТШ'),
    ('ИШНКБ'),
    ('ИШИТР'),
    ('ИШНПТ'),
    ('БШ'),
    ('ИШФВП'),
    ('ИШХБМТ'),
    ('ПИШ'),
    ('ШОН');
CREATE TABLE user_roles_catalog(
    role_id SERIAL PRIMARY KEY,
    role_name varchar(31) UNIQUE NOT NULL
);
INSERT INTO user_roles_catalog (role_name)
VALUES ('Admin'),
    ('Curator'),
    ('Default'),
    ('Mentor'),
    ('Moderator'),
    ('Roop'),
    ('Student'),
    ('Teacher');
CREATE TABLE IF NOT EXISTS user_roles (
    user_id INT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    role_id INT NOT NULL REFERENCES user_roles_catalog(role_id) ON DELETE CASCADE,
    PRIMARY KEY (user_id, role_id)
);
CREATE TABLE IF NOT EXISTS user_roles_schools (
    user_id INT NOT NULL,
    role_id INT NOT NULL,
    school_id INT NOT NULL REFERENCES schools_catalog(school_id),
    PRIMARY KEY (user_id, role_id, school_id),
    FOREIGN KEY (user_id, role_id) REFERENCES user_roles(user_id, role_id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS user_roles_projects (
    user_id INT NOT NULL,
    role_id INT NOT NULL,
    project_id VARCHAR(10) NOT NULL,
    PRIMARY KEY (user_id, role_id, project_id),
    FOREIGN KEY (user_id, role_id) REFERENCES user_roles(user_id, role_id) ON DELETE CASCADE
);
CREATE TABLE IF NOT EXISTS user_student_details (
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    course_id INT NOT NULL REFERENCES courses_catalog(course_id),
    study_group VARCHAR(63) NOT NULL
);
CREATE EXTENSION IF NOT EXISTS pg_trgm;

CREATE INDEX IF NOT EXISTS users_search_trgm_idx
  ON users
    USING GIN (
        lower(email || ' ' || first_name || ' ' || last_name) gin_trgm_ops
    );