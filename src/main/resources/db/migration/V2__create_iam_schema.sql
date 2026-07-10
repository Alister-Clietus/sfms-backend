-- -----------------------------------------------------------------------------
-- Migration: V2__create_iam_schema.sql
-- Description: Establishes the Identity and Access Management (IAM) schema (Sec 14.4).
-- -----------------------------------------------------------------------------

-- Core Users Table
CREATE TABLE users (
                       id UUID PRIMARY KEY,
                       google_subject_id VARCHAR(255) UNIQUE NOT NULL,
                       email VARCHAR(255) UNIQUE NOT NULL,
                       display_name VARCHAR(255),
                       status VARCHAR(50) DEFAULT 'PENDING_ROLE_ASSIGNMENT' NOT NULL,
                       created_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,
                       updated_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL
);

-- User Roles Table (Mapping users to their permissions)
CREATE TABLE user_roles (
                            id UUID PRIMARY KEY,
                            user_id UUID NOT NULL REFERENCES users(id) ON DELETE CASCADE,
                            role_code VARCHAR(50) NOT NULL,
                            assigned_by UUID REFERENCES users(id) ON DELETE SET NULL,
                            assigned_at TIMESTAMP WITH TIME ZONE DEFAULT CURRENT_TIMESTAMP NOT NULL,

    -- BR-040: Prevent duplicate active role assignments for the same user
                            CONSTRAINT uq_user_id_role_code UNIQUE (user_id, role_code)
);

-- Indexing for lookup patterns (Sec 14.8)
CREATE INDEX idx_users_email ON users(email);
CREATE INDEX idx_user_roles_user_id ON user_roles(user_id);