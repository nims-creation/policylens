CREATE TABLE staff_accounts (
    username varchar(64) PRIMARY KEY,
    password_hash varchar(100) NOT NULL,
    role varchar(16) NOT NULL CHECK (role IN ('ADMIN', 'REVIEWER')),
    created_at timestamptz NOT NULL DEFAULT now()
);
