-- -----------------------------------------------------------------------------
-- Migration: V6__create_payment_cycle_schema.sql
-- Description: Establishes the Payment Cycle boundaries.
-- -----------------------------------------------------------------------------

CREATE TABLE payment_cycles (
                                id UUID PRIMARY KEY,
                                cycle_label VARCHAR(50) NOT NULL,
                                start_date DATE NOT NULL,
                                end_date DATE NOT NULL,
                                created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

    -- Ensure no identically dated cycles overlap perfectly
                                CONSTRAINT uq_payment_cycle_dates UNIQUE (start_date, end_date)
);

-- Indexing for temporal lookups
CREATE INDEX idx_payment_cycle_start ON payment_cycles(start_date);