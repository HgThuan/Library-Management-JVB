CREATE TABLE IF NOT EXISTS members (
    id VARCHAR(36) PRIMARY KEY,
    full_name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE,
    phone VARCHAR(32),
    student_code VARCHAR(64) UNIQUE,
    password_hash VARCHAR(255),
    role VARCHAR(32) NOT NULL,
    card_number VARCHAR(64) NOT NULL UNIQUE,
    card_status VARCHAR(32) NOT NULL,
    card_issued_at DATE NOT NULL,
    card_expires_at DATE NOT NULL,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL,
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_members_email ON members (LOWER(email));
CREATE INDEX IF NOT EXISTS idx_members_card_number ON members (card_number);
