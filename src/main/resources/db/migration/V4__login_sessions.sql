-- One row per login. Only the hash of the current refresh token is stored.
CREATE TABLE login_sessions (
    id          UUID PRIMARY KEY,
    customer_id BIGINT                      NOT NULL REFERENCES customers (id),
    token_hash  VARCHAR(64)                 NOT NULL,
    expires_at  TIMESTAMP(6) WITH TIME ZONE NOT NULL
);

CREATE INDEX idx_login_sessions_customer_id ON login_sessions (customer_id);
