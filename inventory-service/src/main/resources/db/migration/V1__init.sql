CREATE TABLE IF NOT EXISTS book_copies (
    copy_code VARCHAR(64) PRIMARY KEY,
    book_id VARCHAR(36) NOT NULL,
    location VARCHAR(120) NOT NULL,
    status VARCHAR(32) NOT NULL,
    held_by_loan_id VARCHAR(36),
    version BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_book_copies_book_id ON book_copies (book_id);
CREATE INDEX IF NOT EXISTS idx_book_copies_book_status ON book_copies (book_id, status);
