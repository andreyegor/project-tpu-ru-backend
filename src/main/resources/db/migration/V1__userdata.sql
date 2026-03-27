CREATE TABLE users(
    user_id INT PRIMARY KEY,
    email varchar(255) NOT NULL,
    profile_picture VARCHAR(2048),
    first_name varchar(255) NOT NULL,
    last_name varchar(255) NOT NULL,
    bio varchar(511) NOT NULL,
    skills varchar(255) NOT NULL,
    experience varchar(255) NOT NULL,
    excluded_capabilities TEXT[] NOT NULL DEFAULT '{}'::text[]
);

CREATE TABLE user_student_courses_catalog(
    course_id SERIAL PRIMARY KEY,
    course_name varchar(31) UNIQUE NOT NULL
);

INSERT INTO user_student_courses_catalog (course_name)
VALUES ('1'), ('2'), ('3'), ('4'), ('5'), ('6'), ('1 магистратура'), ('2 магистратура');

CREATE TABLE user_student_schools_catalog(
    school_id SERIAL PRIMARY KEY,
    school_name varchar(50) UNIQUE NOT NULL
);

INSERT INTO user_student_schools_catalog (school_name)
VALUES ('ИШПР'), ('ИШЭ'), ('ИЯТШ'), ('ИШНКБ'), ('ИШИТР'), ('ИШНПТ'), ('БШ'), ('ИШФВП'), ('ИШХБМТ'), ('ПИШ'), ('ШОН');

-- Student role
CREATE TABLE user_roles_students(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    course_id INT NOT NULL REFERENCES user_student_courses_catalog(course_id),
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    study_group VARCHAR(63) NOT NULL
);

-- Moderator role
CREATE TABLE user_roles_moderator(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE user_moderator_schools(
    user_id INT NOT NULL REFERENCES user_roles_moderator(user_id) ON DELETE CASCADE,
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    PRIMARY KEY (user_id, school_id)
);

-- Curator role
CREATE TABLE user_roles_curator(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE user_curator_schools(
    user_id INT NOT NULL REFERENCES user_roles_curator(user_id) ON DELETE CASCADE,
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    PRIMARY KEY (user_id, school_id)
);

-- Admin role
CREATE TABLE user_roles_admin(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE user_admin_schools(
    user_id INT NOT NULL REFERENCES user_roles_admin(user_id) ON DELETE CASCADE,
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    PRIMARY KEY (user_id, school_id)
);

-- Roop role
CREATE TABLE user_roles_roop(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE user_roop_schools(
    user_id INT NOT NULL REFERENCES user_roles_roop(user_id) ON DELETE CASCADE,
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    PRIMARY KEY (user_id, school_id)
);

-- Mentor role
CREATE TABLE user_roles_mentor(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE user_mentor_schools(
    user_id INT NOT NULL REFERENCES user_roles_mentor(user_id) ON DELETE CASCADE,
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    PRIMARY KEY (user_id, school_id)
);

CREATE TABLE user_mentor_projects(
    user_id INT NOT NULL REFERENCES user_roles_mentor(user_id) ON DELETE CASCADE,
    project_id VARCHAR(10) NOT NULL,
    PRIMARY KEY (user_id, project_id)
);

-- Teacher role
CREATE TABLE user_roles_teacher(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE
);

CREATE TABLE user_teacher_schools(
    user_id INT NOT NULL REFERENCES user_roles_teacher(user_id) ON DELETE CASCADE,
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    PRIMARY KEY (user_id, school_id)
);

CREATE TABLE user_teacher_projects(
    user_id INT NOT NULL REFERENCES user_roles_teacher(user_id) ON DELETE CASCADE,
    project_id VARCHAR(10) NOT NULL,
    PRIMARY KEY (user_id, project_id)
);
