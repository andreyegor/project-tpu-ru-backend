-- Спринты проектов
CREATE TABLE sprints (
    sprint_id VARCHAR(16) PRIMARY KEY,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    CHECK (start_date <= end_date)
);

CREATE TABLE sprint_student_hours (
    sprint_id VARCHAR(16) NOT NULL REFERENCES sprints (sprint_id) ON DELETE CASCADE,
    project_id VARCHAR(8) NOT NULL REFERENCES projects (project_id) ON DELETE CASCADE,
    student_id INT NOT NULL REFERENCES users (user_id) ON DELETE CASCADE,
    week_number INT NOT NULL CHECK (week_number IN (1, 2)),
    hours_worked INT NOT NULL CHECK (hours_worked >= 0 AND hours_worked <= 40),
    PRIMARY KEY (sprint_id, project_id, student_id, week_number)
);

CREATE INDEX idx_sprint_student_hours_student ON sprint_student_hours (student_id);

CREATE TABLE student_score_balances (
    student_id INT PRIMARY KEY REFERENCES users (user_id) ON DELETE CASCADE,
    discipline_target INT NOT NULL DEFAULT 60 CHECK (discipline_target >= 0),
    current_discipline_score INT NOT NULL DEFAULT 0 CHECK (current_discipline_score >= 0),
    store_currency INT NOT NULL DEFAULT 0 CHECK (store_currency >= 0),
    CHECK (current_discipline_score <= discipline_target)
);

CREATE TABLE score_transactions (
    id VARCHAR(16) PRIMARY KEY,
    student_id INT NOT NULL REFERENCES student_score_balances (student_id) ON DELETE CASCADE,
    amount INT NOT NULL CHECK (amount >= 0),
    is_credit BOOLEAN NOT NULL, -- на будущее - true для начислений, false для списаний
    tx_type VARCHAR(50) NOT NULL CHECK (tx_type IN ('EarnedFromSprint', 'AdminAdjustment', 'StorePurchase')),

    -- Для EarnedFromSprint
    sprint_id VARCHAR(16) REFERENCES sprints (sprint_id) ON DELETE SET NULL,
    project_id VARCHAR(8) REFERENCES projects (project_id) ON DELETE SET NULL,
    week_number INT CHECK (week_number IN (1, 2)),

    -- Для AdminAdjustment
    admin_id INT REFERENCES users (user_id) ON DELETE SET NULL,
    reason VARCHAR(255),

    -- Для StorePurchase
    store_item_id VARCHAR(16),

    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),

    CHECK (
        (tx_type = 'EarnedFromSprint' AND sprint_id IS NOT NULL AND project_id IS NOT NULL AND week_number IS NOT NULL AND admin_id IS NULL AND reason IS NULL AND store_item_id IS NULL) OR
        (tx_type = 'AdminAdjustment' AND admin_id IS NOT NULL AND reason IS NOT NULL AND sprint_id IS NULL AND project_id IS NULL AND week_number IS NULL AND store_item_id IS NULL) OR
        (tx_type = 'StorePurchase' AND store_item_id IS NOT NULL AND sprint_id IS NULL AND project_id IS NULL AND week_number IS NULL AND admin_id IS NULL AND reason IS NULL)
    )
);

CREATE INDEX idx_score_transactions_student ON score_transactions (student_id);

-- Сид глобальных спринтов на 2026 год
INSERT INTO sprints (sprint_id, start_date, end_date) VALUES
('2026_01_S1', '2026-01-01', '2026-01-15'),
('2026_01_S2', '2026-01-16', '2026-01-31'),
('2026_02_S1', '2026-02-01', '2026-02-13'),
('2026_02_S2', '2026-02-14', '2026-02-28'),
('2026_03_S1', '2026-03-01', '2026-03-13'),
('2026_03_S2', '2026-03-14', '2026-03-31'),
('2026_04_S1', '2026-04-01', '2026-04-15'),
('2026_04_S2', '2026-04-16', '2026-04-30'),
('2026_05_S1', '2026-05-01', '2026-05-15'),
('2026_05_S2', '2026-05-16', '2026-05-31'),
('2026_06_S1', '2026-06-01', '2026-06-15'),
('2026_06_S2', '2026-06-16', '2026-06-30'),
('2026_07_S1', '2026-07-01', '2026-07-15'),
('2026_07_S2', '2026-07-16', '2026-07-31'),
('2026_08_S1', '2026-08-01', '2026-08-14'),
('2026_08_S2', '2026-08-15', '2026-08-31'),
('2026_09_S1', '2026-09-01', '2026-09-15'),
('2026_09_S2', '2026-09-16', '2026-09-30'),
('2026_10_S1', '2026-10-01', '2026-10-15'),
('2026_10_S2', '2026-10-16', '2026-10-31'),
('2026_11_S1', '2026-11-01', '2026-11-13'),
('2026_11_S2', '2026-11-14', '2026-11-30'),
('2026_12_S1', '2026-12-01', '2026-12-15'),
('2026_12_S2', '2026-12-16', '2026-12-31')
ON CONFLICT (sprint_id) DO NOTHING;

-- Сид глобальных спринтов на 2027 год
INSERT INTO sprints (sprint_id, start_date, end_date) VALUES
('2027_01_S1', '2027-01-01', '2027-01-15'),
('2027_01_S2', '2027-01-16', '2027-01-31'),
('2027_02_S1', '2027-02-01', '2027-02-12'),
('2027_02_S2', '2027-02-13', '2027-02-28'),
('2027_03_S1', '2027-03-01', '2027-03-15'),
('2027_03_S2', '2027-03-16', '2027-03-31'),
('2027_04_S1', '2027-04-01', '2027-04-15'),
('2027_04_S2', '2027-04-16', '2027-04-30'),
('2027_05_S1', '2027-05-01', '2027-05-14'),
('2027_05_S2', '2027-05-15', '2027-05-31'),
('2027_06_S1', '2027-06-01', '2027-06-15'),
('2027_06_S2', '2027-06-16', '2027-06-30'),
('2027_07_S1', '2027-07-01', '2027-07-15'),
('2027_07_S2', '2027-07-16', '2027-07-31'),
('2027_08_S1', '2027-08-01', '2027-08-13'),
('2027_08_S2', '2027-08-14', '2027-08-31'),
('2027_09_S1', '2027-09-01', '2027-09-15'),
('2027_09_S2', '2027-09-16', '2027-09-30'),
('2027_10_S1', '2027-10-01', '2027-10-15'),
('2027_10_S2', '2027-10-16', '2027-10-31'),
('2027_11_S1', '2027-11-01', '2027-11-15'),
('2027_11_S2', '2027-11-16', '2027-11-30'),
('2027_12_S1', '2027-12-01', '2027-12-15'),
('2027_12_S2', '2027-12-16', '2027-12-31')
ON CONFLICT (sprint_id) DO NOTHING;