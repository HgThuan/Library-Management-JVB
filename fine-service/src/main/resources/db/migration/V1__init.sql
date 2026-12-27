CREATE TABLE IF NOT EXISTS fines (
    id VARCHAR(36) PRIMARY KEY,
    loan_id VARCHAR(36) NOT NULL UNIQUE,
    member_id VARCHAR(36) NOT NULL,
    overdue_days BIGINT NOT NULL,
    daily_rate NUMERIC(12, 2) NOT NULL,
    amount NUMERIC(12, 2) NOT NULL,
    status VARCHAR(32) NOT NULL,
    source_event_id VARCHAR(64) UNIQUE,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_fines_member_id ON fines (member_id);
CREATE INDEX IF NOT EXISTS idx_fines_status ON fines (status);
