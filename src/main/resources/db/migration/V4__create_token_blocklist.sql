-- -----------------------------------------------------------------------------
-- Migration: V4__create_token_blocklist.sql
-- Description: Token blocklist for server-side session invalidation (AUTHZ-007)
-- -----------------------------------------------------------------------------

CREATE TABLE token_blocklist (
                                 jti VARCHAR(36) PRIMARY KEY,
                                 expires_at TIMESTAMP WITH TIME ZONE NOT NULL,
                                 created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- Index on expires_at to facilitate fast cleanup of naturally expired blocked tokens
CREATE INDEX idx_token_blocklist_expires_at ON token_blocklist(expires_at);