-- Safe development audit and backfill for storage_bucket identity.
-- This script does NOT move or delete objects. It only updates metadata
-- (storage_bucket) when an operator has verified the object location.
--
-- Run with:
--   docker exec -i revocart-postgres psql -U postgres -d revocart_operations \
--     -f /path/to/storage_bucket_backfill_dev.sql
--
-- Review every result before COMMIT. Keep the transaction open (ROLLBACK by default)
-- until the verified rows and counts look correct.

BEGIN;

-- ---------------------------------------------------------------------------
-- 1. Audit: records with NULL or blank storage_bucket.
-- ---------------------------------------------------------------------------
SELECT 'media_assets' AS table_name,
       id,
       visibility,
       storage_bucket,
       storage_key
FROM media_assets
WHERE storage_bucket IS NULL OR btrim(storage_bucket) = '';

SELECT 'selling_request_attachments' AS table_name,
       id,
       request_id,
       storage_visibility,
       storage_bucket,
       storage_key
FROM selling_request_attachments
WHERE storage_bucket IS NULL OR btrim(storage_bucket) = '';

-- ---------------------------------------------------------------------------
-- 2. Audit: records that still reference the legacy bucket.
-- ---------------------------------------------------------------------------
SELECT 'media_assets' AS table_name, id, storage_bucket, storage_key
FROM media_assets
WHERE storage_bucket = 'revocart-local-media';

SELECT 'selling_request_attachments' AS table_name, id, storage_bucket, storage_key
FROM selling_request_attachments
WHERE storage_bucket = 'revocart-local-media';

-- ---------------------------------------------------------------------------
-- 3. Verified backfill input.
-- Fill this temporary table only after you confirm the object exists in the
-- named bucket (for example with a MinIO HEAD request or mc ls).
-- Do not guess the bucket. Leave a row out if the object cannot be found.
-- ---------------------------------------------------------------------------
CREATE TEMP TABLE verified_object_locations (
    table_name TEXT NOT NULL CHECK (table_name IN ('media_assets', 'selling_request_attachments')),
    record_id UUID NOT NULL,
    bucket_name TEXT NOT NULL,
    PRIMARY KEY (table_name, record_id)
);

-- Example verified rows (uncomment and edit only after verification):
-- INSERT INTO verified_object_locations (table_name, record_id, bucket_name) VALUES
--   ('media_assets', 'ec71c920-bbe8-466b-b5c3-51808f0c3f5f', 'revocart-local-media');

-- ---------------------------------------------------------------------------
-- 4. Backfill only verified rows. Rows without a verified entry stay NULL.
-- ---------------------------------------------------------------------------
UPDATE media_assets AS m
SET storage_bucket = v.bucket_name
FROM verified_object_locations AS v
WHERE v.table_name = 'media_assets'
  AND v.record_id = m.id
  AND (m.storage_bucket IS NULL OR btrim(m.storage_bucket) = '');

UPDATE selling_request_attachments AS a
SET storage_bucket = v.bucket_name
FROM verified_object_locations AS v
WHERE v.table_name = 'selling_request_attachments'
  AND v.record_id = a.id
  AND (a.storage_bucket IS NULL OR btrim(a.storage_bucket) = '');

-- ---------------------------------------------------------------------------
-- 5. Report the result.
-- ---------------------------------------------------------------------------
SELECT 'media_assets' AS table_name,
       count(*) FILTER (WHERE storage_bucket IS NULL OR btrim(storage_bucket) = '') AS remaining_null,
       count(*) AS total
FROM media_assets
UNION ALL
SELECT 'selling_request_attachments',
       count(*) FILTER (WHERE storage_bucket IS NULL OR btrim(storage_bucket) = ''),
       count(*)
FROM selling_request_attachments;

-- Keep changes only after review:
-- COMMIT;
-- Otherwise:
ROLLBACK;
EOF