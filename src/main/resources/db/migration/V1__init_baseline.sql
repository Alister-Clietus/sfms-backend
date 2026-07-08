-- -----------------------------------------------------------------------------
-- Migration: V1__init_baseline.sql
-- Description: Baseline schema marker for Flyway initialization.
-- -----------------------------------------------------------------------------
-- This file deliberately contains no DDL. Its purpose is to initialize the
-- flyway_schema_history table safely and establish the migration baseline
-- (DB-MIG-001) before Domain-specific tables are introduced.
-- -----------------------------------------------------------------------------

SELECT 1;