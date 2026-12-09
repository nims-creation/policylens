CREATE TABLE comparison_batches (
    id uuid PRIMARY KEY,
    input jsonb NOT NULL
);
CREATE TABLE comparison_jobs (
    batch_id uuid NOT NULL REFERENCES comparison_batches(id),
    position integer NOT NULL,
    claim_reference text NOT NULL,
    bill_id bigint NOT NULL,
    form_id bigint NOT NULL,
    outcome text,
    difference numeric,
    PRIMARY KEY (batch_id, position)
);
CREATE INDEX comparison_pending ON comparison_jobs(batch_id, position) WHERE outcome IS NULL;
