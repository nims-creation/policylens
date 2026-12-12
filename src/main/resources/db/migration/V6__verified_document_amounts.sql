CREATE TABLE verified_document_amounts (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    document_id BIGINT NOT NULL REFERENCES claim_documents(id) ON DELETE CASCADE,
    document_role VARCHAR(4) NOT NULL CHECK (document_role IN ('BILL','FORM')),
    page_number INTEGER NOT NULL CHECK (page_number > 0),
    amount_inr NUMERIC(12,2) NOT NULL CHECK (amount_inr > 0),
    bill_number VARCHAR(128),
    reviewer_id VARCHAR(128) NOT NULL,
    verified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX verified_amount_latest ON verified_document_amounts(document_id, id DESC);
