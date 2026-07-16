-- -----------------------------------------------------------------------------
-- Migration: V7__create_contribution_obligation_schema.sql
-- Description: Tracks per-cycle financial obligations for contributors.
-- -----------------------------------------------------------------------------

CREATE TABLE contribution_obligations (
                                          id UUID PRIMARY KEY,
                                          contributor_id UUID NOT NULL,
                                          payment_cycle_id UUID NOT NULL,
                                          amount NUMERIC(14,2) NOT NULL,
                                          generated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

    -- DB-REF-002: Restrict deletions of core entities referenced by financial records
                                          CONSTRAINT fk_obligation_contributor FOREIGN KEY (contributor_id) REFERENCES contributors(id) ON DELETE RESTRICT,
                                          CONSTRAINT fk_obligation_cycle FOREIGN KEY (payment_cycle_id) REFERENCES payment_cycles(id) ON DELETE RESTRICT,

    -- A contributor can only have one obligation record per cycle
                                          CONSTRAINT uq_contributor_cycle_obligation UNIQUE (contributor_id, payment_cycle_id)
);