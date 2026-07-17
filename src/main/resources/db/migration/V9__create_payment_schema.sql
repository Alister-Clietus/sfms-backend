-- -----------------------------------------------------------------------------
-- Migration: V9__create_payment_schema.sql
-- Description: Establishes the Contributor Payment record (Section 14.4).
-- -----------------------------------------------------------------------------

CREATE TABLE payments (
                          id UUID PRIMARY KEY,
                          contributor_id UUID NOT NULL,
                          payment_cycle_id UUID NOT NULL,
                          amount NUMERIC(12,2) NOT NULL,
                          transaction_date DATE NOT NULL,
                          transaction_id VARCHAR(100) NOT NULL,
                          screenshot_document_id UUID,
                          status VARCHAR(50) DEFAULT 'PENDING_VERIFICATION' NOT NULL,
                          created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
                          updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

                          CONSTRAINT fk_payment_contributor FOREIGN KEY (contributor_id) REFERENCES contributors(id) ON DELETE RESTRICT,
                          CONSTRAINT fk_payment_cycle FOREIGN KEY (payment_cycle_id) REFERENCES payment_cycles(id) ON DELETE RESTRICT,
                          CONSTRAINT fk_payment_screenshot FOREIGN KEY (screenshot_document_id) REFERENCES documents(id) ON DELETE RESTRICT
);

-- Essential indexes for reconciliation queries (Day 10) and performance (Section 14.8)
CREATE INDEX idx_payments_contributor_cycle ON payments(contributor_id, payment_cycle_id);
CREATE INDEX idx_payments_status ON payments(status);