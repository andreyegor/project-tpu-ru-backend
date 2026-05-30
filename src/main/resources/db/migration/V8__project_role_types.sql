CREATE TABLE project_role_types_catalog(
    role_type_id VARCHAR(16) PRIMARY KEY,
    name VARCHAR(64) UNIQUE NOT NULL
);

ALTER TABLE project_roles
    DROP COLUMN meta_name,
    ADD COLUMN role_type_id VARCHAR(16) NOT NULL REFERENCES project_role_types_catalog(role_type_id) ON DELETE RESTRICT; -- админ не сможет удалить тип роли, если он уже используется в каком-то проекте
