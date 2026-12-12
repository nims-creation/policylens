ALTER TABLE policy_versions ADD COLUMN active boolean NOT NULL DEFAULT true;

-- Bundled editions keep their existing filesystem keys. Imported editions use immutable snapshots.
CREATE TABLE policy_sources (
    policy_id bigint PRIMARY KEY REFERENCES policy_versions(id),
    sha256 char(64) UNIQUE NOT NULL,
    pdf bytea NOT NULL,
    pages text[] NOT NULL CHECK (cardinality(pages) > 0),
    created_at timestamptz NOT NULL DEFAULT now()
);

CREATE TABLE policy_index_jobs (
    policy_id bigint PRIMARY KEY REFERENCES policy_sources(policy_id),
    state text NOT NULL DEFAULT 'QUEUED' CHECK (state IN ('QUEUED','RUNNING','RETRY_WAIT','FAILED','READY')),
    completed_pages integer NOT NULL DEFAULT 0,
    skipped_pages integer NOT NULL DEFAULT 0,
    indexed_chunks integer NOT NULL DEFAULT 0,
    batch_offset integer NOT NULL DEFAULT 0,
    failures integer NOT NULL DEFAULT 0,
    next_attempt timestamptz NOT NULL DEFAULT now(),
    last_error text,
    lease uuid
);
CREATE INDEX policy_jobs_pending ON policy_index_jobs(next_attempt,policy_id)
    WHERE state IN ('QUEUED','RUNNING','RETRY_WAIT');
