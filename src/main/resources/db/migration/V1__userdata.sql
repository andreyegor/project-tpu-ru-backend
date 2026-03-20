CREATE TABLE users(
    user_id INT PRIMARY KEY,
    email varchar(255) NOT NULL,
    profile_picture VARCHAR(2048) NOT NULL,
    first_name varchar(255) NOT NULL,
    last_name varchar(255) NOT NULL,
    bio varchar(511) NOT NULL,
    skills varchar(255) NOT NULL,
    experience varchar(255) NOT NULL,
    excluded_capabilities TEXT[] NOT NULL DEFAULT '{}'::text[];
);
CREATE TABLE user_student_courses_catalog(
    course_id SERIAL PRIMARY KEY,
    course_name varchar(31) UNIQUE NOT NULL
);
INSERT INTO user_student_courses_catalog (course_name)
values ('1'),
    ('2'),
    ('3'),
    ('4'),
    ('5'),
    ('6'),
    ('1 магистратура'),
    ('2 магистратура');
CREATE TABLE user_student_schools_catalog(
    school_id SERIAL PRIMARY KEY,
    school_name varchar(50) UNIQUE NOT NULL
);
INSERT INTO user_student_schools_catalog (school_name)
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
CREATE TABLE students(
    user_id INT PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    course_id INT NOT NULL REFERENCES user_student_courses_catalog(course_id),
    school_id INT NOT NULL REFERENCES user_student_schools_catalog(school_id),
    study_group varchar(63) NOT NULL
);
CREATE TABLE user_roles_catalog (
    role_id SERIAL PRIMARY KEY,
    role_name VARCHAR(255) UNIQUE NOT NULL
);
INSERT INTO user_roles_catalog (role_name)
VALUES 
    ('Default'),
    ('Student');
CREATE TABLE user_roles(
    user_id INT NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    role_id INT NOT NULL REFERENCES user_roles_catalog(role_id),
    PRIMARY KEY(user_id, role_id)
);