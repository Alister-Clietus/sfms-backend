-- -----------------------------------------------------------------------------
-- Migration: V3__create_config_schema.sql
-- Description: Establishes the Configuration Management schema (Sec 14.6).
-- -----------------------------------------------------------------------------

CREATE TABLE config_parameters (
                                   id UUID PRIMARY KEY,
                                   parameter_key VARCHAR(100) NOT NULL,
                                   value NUMERIC(14,2) NOT NULL,
                                   effective_from DATE NOT NULL,
                                   set_by UUID REFERENCES users(id) ON DELETE SET NULL,
                                   set_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

    -- DB-PRIN-007, BR-002: Ensure strict timeline tracking without overlaps
                                   CONSTRAINT uq_parameter_key_effective_from UNIQUE (parameter_key, effective_from)
);

-- Indexing for effective date lookups
CREATE INDEX idx_config_param_key_date ON config_parameters(parameter_key, effective_from);