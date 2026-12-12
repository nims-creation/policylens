-- One shared permit per database. A crashed worker releases its slot by expiry.
CREATE TABLE policy_index_permit (
    singleton boolean PRIMARY KEY CHECK (singleton),
    available_at timestamptz NOT NULL,
    lease uuid
);
INSERT INTO policy_index_permit VALUES (true, now(), NULL);
