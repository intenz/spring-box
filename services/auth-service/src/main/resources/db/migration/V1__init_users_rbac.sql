CREATE TABLE users (
    id          UUID PRIMARY KEY,
    cognito_sub VARCHAR(128) NOT NULL UNIQUE,
    email       VARCHAR(255) NOT NULL UNIQUE,
    full_name   VARCHAR(255),
    role        VARCHAR(32)  NOT NULL CHECK (role IN ('BUYER', 'SELLER', 'ADMIN')),
    status      VARCHAR(32)  NOT NULL DEFAULT 'ACTIVE' CHECK (status IN ('ACTIVE', 'BLOCKED')),
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_users_role ON users(role);
