-- -----------------------------------------------------------------------------
-- Migration: V8__create_document_schema.sql
-- Description: Minimal viable slice for Document storage (Section 15.6 Polymorphism).
-- -----------------------------------------------------------------------------

CREATE TABLE documents (
                           id UUID PRIMARY KEY,
                           document_type VARCHAR(50) NOT NULL,
                           reference_entity_type VARCHAR(50) NOT NULL,
                           reference_entity_id VARCHAR(255) NOT NULL,
                           storage_key VARCHAR(512) NOT NULL UNIQUE,
                           uploaded_by UUID NOT NULL,
                           uploaded_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

                           CONSTRAINT fk_document_uploader FOREIGN KEY (uploaded_by) REFERENCES users(id) ON DELETE RESTRICT
);

-- Index for resolving documents by their parent entity (Polymorphic lookup)
CREATE INDEX idx_documents_reference ON documents(reference_entity_type, reference_entity_id);