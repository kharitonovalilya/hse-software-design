CREATE TABLE build_reports (
    id UUID PRIMARY KEY,
    submission_id UUID NOT NULL UNIQUE,
    analyzed_at TIMESTAMPTZ NOT NULL,
    status VARCHAR(32) NOT NULL CHECK (status IN ('PASSED', 'FAILED'))
);

CREATE TABLE check_results (
    report_id UUID NOT NULL REFERENCES build_reports(id) ON DELETE CASCADE,
    check_order INTEGER NOT NULL CHECK (check_order >= 0),
    code VARCHAR(64) NOT NULL CHECK (code IN (
        'ARCHIVE_FORMAT', 'JAVA_SOURCES', 'BUILD_SYSTEM', 'MAVEN_CONFIG', 'PROJECT_STRUCTURE'
    )),
    status VARCHAR(32) NOT NULL CHECK (status IN ('PASSED', 'FAILED', 'SKIPPED', 'NOT_APPLICABLE')),
    required BOOLEAN NOT NULL,
    message TEXT NOT NULL,
    PRIMARY KEY (report_id, check_order)
);
