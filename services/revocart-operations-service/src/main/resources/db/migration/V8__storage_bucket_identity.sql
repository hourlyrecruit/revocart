-- Persist object storage bucket identity for public/private bucket support.
-- Existing rows keep NULL storage_bucket. The backend resolves NULL to the legacy
-- S3_BUCKET bucket when configured, otherwise to the bucket for the stored visibility.
-- No existing files or metadata are moved or deleted.

ALTER TABLE media_assets
    ADD COLUMN IF NOT EXISTS storage_bucket VARCHAR(255);

ALTER TABLE selling_request_attachments
    ADD COLUMN IF NOT EXISTS storage_visibility VARCHAR(20) NOT NULL DEFAULT 'PRIVATE'
        CHECK (storage_visibility IN ('PUBLIC', 'PRIVATE'));

ALTER TABLE selling_request_attachments
    ADD COLUMN IF NOT EXISTS storage_bucket VARCHAR(255);
