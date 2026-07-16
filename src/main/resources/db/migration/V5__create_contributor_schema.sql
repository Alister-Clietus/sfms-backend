-- -----------------------------------------------------------------------------
-- Migration: V5__create_contributor_schema.sql
-- Description: Establishes the Contributor profile schema (Sec 14.4).
-- -----------------------------------------------------------------------------

CREATE TABLE contributors (
                              id UUID PRIMARY KEY,
                              user_id UUID NOT NULL UNIQUE,
                              join_date DATE NOT NULL,
                              status VARCHAR(50) DEFAULT 'ACTIVE' NOT NULL,
                              created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
                              updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

    -- DB-REF-002: Prevent deletion of a user if a contributor profile exists
                              CONSTRAINT fk_contributor_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE RESTRICT
);