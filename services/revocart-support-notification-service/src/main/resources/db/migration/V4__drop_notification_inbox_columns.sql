-- OD-03: approved exclusion removes buyer notification inbox/read-unread.
-- Archive is_read/read_at before this migration in production if needed.
DROP INDEX IF EXISTS idx_notifications_unread;
ALTER TABLE notifications
    DROP COLUMN IF EXISTS is_read,
    DROP COLUMN IF EXISTS read_at;