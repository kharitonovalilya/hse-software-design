CREATE TABLE submissions (
    id UUID PRIMARY KEY,
    student_id VARCHAR(255) NOT NULL CHECK (student_id ~ '[^[:space:]]'),
    assignment_id BIGINT NOT NULL CHECK (assignment_id > 0),
    submitted_at TIMESTAMPTZ NOT NULL,
    idempotency_key UUID NOT NULL UNIQUE,
    storage_key VARCHAR(255) NOT NULL CHECK (storage_key ~ '[^[:space:]]'),
    original_filename VARCHAR(255) NOT NULL CHECK (original_filename ~ '[^[:space:]]'),
    size BIGINT NOT NULL CHECK (size >= 0),
    checksum VARCHAR(64) NOT NULL CHECK (checksum ~ '^[0-9A-Fa-f]{64}$')
);

CREATE INDEX idx_submissions_assignment_student_time
ON submissions (assignment_id, student_id, submitted_at DESC, id DESC);
