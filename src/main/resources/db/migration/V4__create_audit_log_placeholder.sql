-- -----------------------------------------------------------------------------
-- Migration: V4__create_audit_log_placeholder.sql
-- Description: Early placeholder for Day 17 Audit module to track Day 5 events.
--              Enforces DB-IMMUT-001 (Append-only immutability).
-- -----------------------------------------------------------------------------

CREATE TABLE audit_log_entries (
                                   id UUID PRIMARY KEY,
                                   action_type VARCHAR(100) NOT NULL,
                                   entity_name VARCHAR(100) NOT NULL,
                                   entity_id VARCHAR(255) NOT NULL,
                                   changes_payload JSONB NOT NULL,
                                   performed_by UUID REFERENCES users(id) ON DELETE SET NULL,
                                   performed_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- Indexing for standard audit trail queries
CREATE INDEX idx_audit_entity ON audit_log_entries(entity_name, entity_id);
CREATE INDEX idx_audit_performed_at ON audit_log_entries(performed_at);

-- -----------------------------------------------------------------------------
-- DB-IMMUT-001: Enforce physical immutability at the database role layer.
-- -----------------------------------------------------------------------------
-- Ensure the application user (sfms_user) cannot modify or delete audit records.
-- Note: sfms_user is the default DB_USER configured in the Day 2 setup.
REVOKE UPDATE, DELETE ON audit_log_entries FROM sfms_user;