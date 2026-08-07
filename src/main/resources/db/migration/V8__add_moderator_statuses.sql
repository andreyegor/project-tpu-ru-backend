INSERT INTO
    project_statuses_catalog (status_name)
VALUES
    ('NeedsRework'),
    ('Archived')
ON CONFLICT (status_name) DO NOTHING;
