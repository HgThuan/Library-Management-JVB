CREATE TABLE IF NOT EXISTS loans (
    id VARCHAR(36) PRIMARY KEY,
    member_id VARCHAR(36) NOT NULL,
    book_id VARCHAR(36) NOT NULL,
    copy_code VARCHAR(64) NOT NULL,
    status VARCHAR(32) NOT NULL,
    borrowed_date DATE NOT NULL,
    due_date DATE NOT NULL,
    returned_date DATE,
    overdue_days BIGINT NOT NULL DEFAULT 0,
    renewal_count INT NOT NULL DEFAULT 0,
    max_renewals INT NOT NULL DEFAULT 2,
    idempotency_key VARCHAR(128) UNIQUE,
    notes TEXT,
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_loans_member_id ON loans (member_id);
CREATE INDEX IF NOT EXISTS idx_loans_status_due ON loans (status, due_date);
CREATE INDEX IF NOT EXISTS idx_loans_copy_status ON loans (copy_code, status);
