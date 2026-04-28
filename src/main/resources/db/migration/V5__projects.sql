CREATE TABLE IF NOT EXISTS projects (
                                        project_id VARCHAR(10) PRIMARY KEY,
    project_type VARCHAR(31) NOT NULL, -- 'study', 'case', 'real'
    owner_id INT NOT NULL REFERENCES users(user_id) ON DELETE RESTRICT,
    partner_id UUID REFERENCES project_partners(partner_id) ON DELETE RESTRICT,
    status VARCHAR(31) NOT NULL DEFAULT 'Pending',

    meta JSONB NOT NULL,

    prd_meta JSONB NOT NULL,

    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    approved_at TIMESTAMP WITH TIME ZONE
);