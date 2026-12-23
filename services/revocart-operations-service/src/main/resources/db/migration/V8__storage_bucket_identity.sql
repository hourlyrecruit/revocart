-- Persist object storage bucket identity for public/private bucket support.
-- Existing rows keep NULL storage_bucket. The backend resolves NULL to the bucket
-- for the stored visibility because the legacy S3_BUCKET fallback was removed.
-- This file change is comment-only. Databases that already applied V8 must run
-- Flyway repair once so flyway_schema_history.checksum matches this file.
-- See docs/development/FLYWAY_V8_REPAIR.md. No existing files or metadata are moved or deleted.

ALTER TABLE media_assets
    ADD COLUMN IF NOT EXISTS storage_bucket VARCHAR(255);

ALTER TABLE selling_request_attachments
    ADD COLUMN IF NOT EXISTS storage_visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE'
        CHECK (storage_visibility IN ('PUBLIC', 'PRIVATE'));

ALTER TABLE selling_request_attachments
    ADD COLUMN IF NOT EXISTS storage_bucket VARCHAR(255);
