CREATE TABLE demo_visitors (
    session_id text PRIMARY KEY,
    claim_reference text UNIQUE NOT NULL REFERENCES claims(claim_reference)
);
CREATE TABLE demo_usage (
    usage_day date NOT NULL,
    category text NOT NULL,
    used integer NOT NULL,
    PRIMARY KEY (usage_day,category)
);
